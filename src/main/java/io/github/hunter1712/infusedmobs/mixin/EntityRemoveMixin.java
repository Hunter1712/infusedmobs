package io.github.hunter1712.infusedmobs.mixin;

import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixes into {@link Entity#remove} to apply the removal policy when a mob
 * despawns ({@link Entity.RemovalReason#DISCARDED}) or is removed directly.
 * <p>
 * Chunk unloads use {@code setRemoved} instead of {@code remove}, so live
 * cleanup for those runs from the server entity unload event. Deaths are
 * handled by {@link io.github.hunter1712.infusedmobs.ability.trigger.MobDeathTrigger}.
 */
@Mixin(Entity.class)
public class EntityRemoveMixin {

    @Inject(method = "remove", at = @At("HEAD"))
    private void onRemove(Entity.RemovalReason reason, CallbackInfo ci) {
        if (!(((Object) this) instanceof Mob mob)) return;
        if (!(mob.level() instanceof ServerLevel)) return;

        MobTierManager.applyRemoval(mob, reason);
    }
}
