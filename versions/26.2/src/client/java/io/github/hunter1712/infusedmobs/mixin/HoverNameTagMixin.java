package io.github.hunter1712.infusedmobs.mixin;

import io.github.hunter1712.infusedmobs.tier.NametagPresentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Hover nametags (client shim): for a Mob with a hidden custom name, this
 * decides {@code shouldShowName} from the 32-block, wall-stopped eye ray —
 * suppressing vanilla's own short-range crosshair draw elsewhere — so the
 * hidden tag draws in vanilla nameplate style exactly while hovered.
 * Visible names (mode {@code on}, player-given) keep the vanilla result
 * untouched, so nothing double-draws. Targets {@code LivingEntityRenderer}
 * because Mob renderers dispatch {@code shouldShowName} there.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class HoverNameTagMixin {

    private static final double HOVER_REACH = 32.0;

    // One pick per eye/view/level/tick: shouldShowName runs per mob per
    // frame, but mobs and blocks move per tick (vanilla's own pick cadence).
    private static Vec3 pickEye;
    private static Vec3 pickDir;
    // Weak: a strong level/mob here would pin the last world after disconnect.
    private static WeakReference<Level> pickLevel;
    private static int pickTick;
    private static WeakReference<Mob> pickMob;

    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void infusedmobs$hoverNameTag(LivingEntity entity, double distanceToCameraSq, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Mob mob && mob.getCustomName() != null
                && !mob.isCustomNameVisible()) {
            cir.setReturnValue(isHovered(entity));
        }
    }

    private static boolean isHovered(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return false;
        LocalPlayer player = mc.player;
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0f);
        Level pickedLevel = pickLevel == null ? null : pickLevel.get();
        Mob pickedMob = pickMob == null ? null : pickMob.get();
        if (eye.equals(pickEye) && dir.equals(pickDir) && mc.level == pickedLevel
                && player.tickCount == pickTick) {
            return pickedMob == entity;
        }
        pickEye = eye;
        pickDir = dir;
        pickLevel = new WeakReference<>(mc.level);
        pickTick = player.tickCount;
        pickMob = new WeakReference<>(hoveredMob(mc, player, eye, dir));
        return pickMob.get() == entity;
    }

    private static Mob hoveredMob(Minecraft mc, LocalPlayer player, Vec3 eye, Vec3 dir) {
        Vec3 end = eye.add(dir.scale(HOVER_REACH));
        var hit = mc.level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDistance = hit.getType() == HitResult.Type.MISS
                ? Double.POSITIVE_INFINITY : eye.distanceTo(hit.getLocation());
        List<Mob> candidates = mc.level.getEntities(player, new AABB(eye, end).inflate(1.0),
                        e -> e instanceof Mob && !e.isRemoved())
                .stream().map(Mob.class::cast).toList();
        return NametagPresentation.pickHovered(eye, dir, HOVER_REACH, blockDistance,
                candidates, Mob::getBoundingBox);
    }
}
