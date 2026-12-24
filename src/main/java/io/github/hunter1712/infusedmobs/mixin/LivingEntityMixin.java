package io.github.hunter1712.infusedmobs.mixin;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.tier.InfusionStats;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.Rolled;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixes into {@link LivingEntity} to multiply XP drops based on the
 * mob's assigned {@link MobTier}. Rupture split copies carry their parent
 * Tier, so they pay the same XP treatment through the same path.
 */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {

    @Inject(method = "getExperienceReward", at = @At("RETURN"), cancellable = true)
    private void onGetExperienceReward(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof Mob mob) {
            Rolled roll = MobTierManager.rollOf(mob);
            MobTier tier = roll instanceof Rolled.Tiered tiered ? tiered.tier()
                    : roll instanceof Rolled.Split split ? split.tier() : null;
            if (tier == null) return;
            double multiplier = InfusionStats.xpMultiplier(tier, ModConfig.get());
            cir.setReturnValue((int) Math.round(cir.getReturnValue() * multiplier));
        }
    }
}
