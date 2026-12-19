package io.github.hunter1712.infusedmobs.config;

import java.util.List;
import java.util.Map;

/**
 * One-liner builder for config records in tests.
 * Starts from valid filler values so each test names only what it varies.
 * Delegates to the production copy-builder seeded from those fillers —
 * the field assembly lives in exactly one place (ModConfig).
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
    private ModConfig.AbilityConfigs.Builder abilitiesBuilder;

    private InstanceBuilder() {
        builder = FILLER.toBuilder();
        abilitiesBuilder = FILLER.abilities().toBuilder();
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

    public InstanceBuilder abilities(ModConfig.AbilityConfigs abilities) {
        abilitiesBuilder = abilities == null ? null : abilities.toBuilder();
        builder.abilities(abilities);
        return this;
    }

    public InstanceBuilder bane(ModConfig.StatusAbilityConfig section) {
        abilitiesBuilder.bane(section);
        return this;
    }

    public InstanceBuilder ward(ModConfig.StatusAbilityConfig section) {
        abilitiesBuilder.ward(section);
        return this;
    }

    public InstanceBuilder hellfire(ModConfig.HellfireConfig section) {
        abilitiesBuilder.hellfire(section);
        return this;
    }

    public InstanceBuilder vitriol(ModConfig.VitriolConfig section) {
        abilitiesBuilder.vitriol(section);
        return this;
    }

    public InstanceBuilder siphon(ModConfig.SiphonConfig section) {
        abilitiesBuilder.siphon(section);
        return this;
    }

    public InstanceBuilder thorns(ModConfig.ThornsConfig section) {
        abilitiesBuilder.thorns(section);
        return this;
    }

    public InstanceBuilder combust(ModConfig.CombustConfig section) {
        abilitiesBuilder.combust(section);
        return this;
    }

    public InstanceBuilder rupture(ModConfig.RuptureConfig section) {
        abilitiesBuilder.rupture(section);
        return this;
    }

    public InstanceBuilder bequest(ModConfig.BequestConfig section) {
        abilitiesBuilder.bequest(section);
        return this;
    }

    public InstanceBuilder tickInterval(Integer ticks) {
        builder.tickIntervalTicks(ticks);
        return this;
    }

    public InstanceBuilder summonRange(Double blocks) {
        builder.summonRangeBlocks(blocks);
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
        if (abilitiesBuilder != null) {
            builder.abilities(abilitiesBuilder.build());
        }
        return builder.build();
    }
}
