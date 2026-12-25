package io.github.hunter1712.infusedmobs.client;

import io.github.hunter1712.infusedmobs.tier.NametagPresentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Shared body of every Versioned Source Set's {@code HoverNameTagMixin}:
 * for a Mob with a hidden custom name, the hover verdict from the
 * 32-block, wall-stopped eye ray. The per-version mixin keeps only its
 * {@code shouldShowName} descriptor line and forwards here, so a
 * client-hover fix lands once; the descriptor content itself is pinned by
 * the manifest parity guard. Loaded only on the client (the mixin is
 * client-only), so the client-class references never run on a server.
 * Outside {@code .mixin}: Mixin forbids direct references to mixin-package
 * classes, which crashed the client on first {@code shouldShowName}.
 */
public final class HoverNameTagLogic {

    private static final double HOVER_REACH = 32.0;

    // One pick per level/tick: shouldShowName runs per mob per frame, but
    // mobs and blocks move per tick (vanilla's own pick cadence), so camera
    // panning within a tick reuses the pick instead of rescanning.
    // Weak: a strong level/mob here would pin the last world after disconnect.
    private static WeakReference<Level> pickLevel;
    private static int pickTick;
    private static WeakReference<Mob> pickMob;

    private HoverNameTagLogic() {}

    /**
     * Hover verdict for a hidden-name Mob, or null when the vanilla
     * {@code shouldShowName} result must stand untouched (not a Mob, no
     * custom name, or a visible name).
     */
    public static Boolean hoverOverride(Entity entity) {
        if (entity instanceof Mob mob && mob.getCustomName() != null
                && !mob.isCustomNameVisible()
                && NametagPresentation.isModTag(mob.getCustomName().getString())) {
            return isHovered(entity);
        }
        return null;
    }

    private static boolean isHovered(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return false;
        LocalPlayer player = mc.player;
        Level pickedLevel = pickLevel == null ? null : pickLevel.get();
        Mob pickedMob = pickMob == null ? null : pickMob.get();
        if (mc.level == pickedLevel && player.tickCount == pickTick) {
            return pickedMob == entity;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0f);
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
