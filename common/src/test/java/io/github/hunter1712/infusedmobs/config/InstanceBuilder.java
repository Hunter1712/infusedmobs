package io.github.hunter1712.infusedmobs.config;

import java.util.List;
import java.util.Map;

/**
 * One-liner builder for config records in tests.
 * Starts from valid filler values so each test names only what it varies.
 * Delegates to the production copy-builder seeded from those fillers —
 * the 17-field assembly lives in exactly one place (ModConfig).
 */
public final class InstanceBuilder {

    /** Filler Tier values for tests that only vary other fields. */
    private static final ModConfig.TierConfig VALID_TIER =
            new ModConfig.TierConfig(0.1, 1, 1.0, 1.0);

    /** Filler Instance the copy-builder is seeded from (see {@link #valid()}). */
    private static final ModConfig.Instance FILLER = ModConfig.Instance.defaults().toBuilder()
            .cinder(VALID_TIER).shade(VALID_TIER).doom(VALID_TIER).voidTier(VALID_TIER)
            .showNametags(true)
            .configVersion(4)
            .build();

    private final ModConfig.Instance.Builder builder;

    private InstanceBuilder() {
        builder = FILLER.toBuilder();
    }

    public static InstanceBuilder valid() {
        return new InstanceBuilder();
    }

    public static ModConfig.TierConfig validTier() {
        return VALID_TIER;
    }

    public InstanceBuilder cinder(ModConfig.TierConfig tier) {
        builder.cinder(tier);
        return this;
    }

    public InstanceBuilder shade(ModConfig.TierConfig tier) {
        builder.shade(tier);
        return this;
    }

    public InstanceBuilder doom(ModConfig.TierConfig tier) {
        builder.doom(tier);
        return this;
    }

    public InstanceBuilder voidTier(ModConfig.TierConfig tier) {
        builder.voidTier(tier);
        return this;
    }

    public InstanceBuilder hurtDuration(int duration) {
        builder.hurtEffectDuration(duration);
        return this;
    }

    public InstanceBuilder tickDuration(int duration) {
        builder.tickEffectDuration(duration);
        return this;
    }

    public InstanceBuilder infernoSeconds(int seconds) {
        builder.infernoFireSeconds(seconds);
        return this;
    }

    public InstanceBuilder acidDamage(int damage) {
        builder.acidArmorDamage(damage);
        return this;
    }

    public InstanceBuilder hurtAmplifier(int amplifier) {
        builder.hurtEffectAmplifier(amplifier);
        return this;
    }

    public InstanceBuilder tickAmplifier(int amplifier) {
        builder.tickEffectAmplifier(amplifier);
        return this;
    }

    public InstanceBuilder explosion(float power) {
        builder.combustExplosionPower(power);
        return this;
    }

    public InstanceBuilder blacklist(List<String> blacklist) {
        builder.worldBlacklist(blacklist);
        return this;
    }

    public InstanceBuilder mobBlacklist(List<String> blacklist) {
        builder.mobBlacklist(blacklist);
        return this;
    }

    public InstanceBuilder disabledAbilities(List<String> ids) {
        builder.disabledAbilities(ids);
        return this;
    }

    public InstanceBuilder multipliers(Map<String, Double> multipliers) {
        builder.worldChanceMultipliers(multipliers);
        return this;
    }

    public InstanceBuilder version(int version) {
        builder.configVersion(version);
        return this;
    }

    public ModConfig.Instance build() {
        return builder.build();
    }
}
