package io.github.hunter1712.infusedmobs.platform;

import io.github.hunter1712.infusedmobs.ability.EffectToken;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * Typed token carrying a {@code Holder<MobEffect>} effect — no casts at the
 * boundary. The holder shape is stable on every Versioned Source Set, so
 * this one implementation lives in common; adapters only pick which holder.
 */
record HolderToken(Holder<MobEffect> effect) implements EffectToken {

    @Override
    public void applyHurt(LivingEntity target, int duration, int amplifier) {
        target.addEffect(new MobEffectInstance(effect, duration, amplifier));
    }

    @Override
    public void applyTick(LivingEntity mob, int duration, int amplifier) {
        mob.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false, false));
    }
}
