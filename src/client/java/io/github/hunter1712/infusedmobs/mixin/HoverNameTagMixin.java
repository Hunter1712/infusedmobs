package io.github.hunter1712.infusedmobs.mixin;

import io.github.hunter1712.infusedmobs.client.HoverNameTagLogic;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hover nametags (client shim): for a Mob with a hidden custom name, this
 * decides {@code shouldShowName} from the 32-block, wall-stopped eye ray —
 * suppressing vanilla's own short-range crosshair draw elsewhere — so the
 * hidden tag draws in vanilla nameplate style exactly while hovered.
 * Visible names (mode {@code on}, player-given) keep the vanilla result
 * untouched, so nothing double-draws. Targets {@code LivingEntityRenderer}
 * because Mob renderers dispatch {@code shouldShowName} there. The body
 * lives once in {@code HoverNameTagLogic}; only the descriptor below is
 * per-version.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class HoverNameTagMixin {

    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void infusedmobs$hoverNameTag(LivingEntity entity, double distanceToCameraSq, CallbackInfoReturnable<Boolean> cir) {
        Boolean override = HoverNameTagLogic.hoverOverride(entity);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
