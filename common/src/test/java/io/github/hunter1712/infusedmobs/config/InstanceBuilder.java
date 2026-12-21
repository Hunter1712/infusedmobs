package io.github.hunter1712.infusedmobs.config;

import java.util.List;
import java.util.Map;

/**
 * One-liner builder for config records in tests.
 * Starts from valid filler values so each test names only what it varies.
 * Delegates to the production copy-builder seeded from those fillers —
 * the field assembly lives in exactly one place (ModConfig). Per-Ability
 * sections are tracked field-by-field here (test-only assembly).
 */
public final class InstanceBuilder {

    /** Filler Tier values for tests that only vary other fields. */
    private static final ModConfig.TierConfig VALID_TIER =
            new ModConfig.TierConfig(0.1, 1, 1.0, 1.0);

    /** Filler Instance the copy-builder is seeded from (see {@link #valid()}). */
    private static final ModConfig.Instance FILLER = ModConfig.Instance.defaults().toBuilder()
            .cinder(VALID_TIER).shade(VALID_TIER).doom(VALID_TIER).voidTier(VALID_TIER)
            .nametagMode("on")
            .configVersion(4)
            .build();

    private final ModConfig.Instance.Builder builder;
    private ModConfig.StatusAbilityConfig bane;
    private ModConfig.StatusAbilityConfig chill;
    private ModConfig.StatusAbilityConfig decay;
    private ModConfig.StatusAbilityConfig hex;
    private ModConfig.HellfireConfig hellfire;
    private ModConfig.VitriolConfig vitriol;
    private ModConfig.SiphonConfig siphon;
    private ModConfig.ThornsConfig thorns;
    private ModConfig.StatusAbilityConfig ward;
    private ModConfig.StatusAbilityConfig frenzy;
    private ModConfig.StatusAbilityConfig wraith;
    private ModConfig.StatusAbilityConfig blight;
    private ModConfig.RuptureConfig rupture;
    private ModConfig.CombustConfig combust;
    private ModConfig.BequestConfig bequest;
    private boolean abilitiesTouched;

    private InstanceBuilder() {
        builder = FILLER.toBuilder();
        abilities(FILLER.abilities());
        abilitiesTouched = false;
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
        if (abilities == null) {
            builder.abilities(null);
            abilitiesTouched = false;
            return this;
        }
        bane = abilities.bane();
        chill = abilities.chill();
        decay = abilities.decay();
        hex = abilities.hex();
        hellfire = abilities.hellfire();
        vitriol = abilities.vitriol();
        siphon = abilities.siphon();
        thorns = abilities.thorns();
        ward = abilities.ward();
        frenzy = abilities.frenzy();
        wraith = abilities.wraith();
        blight = abilities.blight();
        rupture = abilities.rupture();
        combust = abilities.combust();
        bequest = abilities.bequest();
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder bane(ModConfig.StatusAbilityConfig section) {
        bane = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder ward(ModConfig.StatusAbilityConfig section) {
        ward = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder hellfire(ModConfig.HellfireConfig section) {
        hellfire = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder vitriol(ModConfig.VitriolConfig section) {
        vitriol = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder siphon(ModConfig.SiphonConfig section) {
        siphon = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder thorns(ModConfig.ThornsConfig section) {
        thorns = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder combust(ModConfig.CombustConfig section) {
        combust = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder rupture(ModConfig.RuptureConfig section) {
        rupture = section;
        abilitiesTouched = true;
        return this;
    }

    public InstanceBuilder bequest(ModConfig.BequestConfig section) {
        bequest = section;
        abilitiesTouched = true;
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

    public InstanceBuilder nametagMode(String mode) {
        builder.nametagMode(mode);
        return this;
    }

    public InstanceBuilder version(int version) {
        builder.configVersion(version);
        return this;
    }

    public ModConfig.Instance build() {
        if (abilitiesTouched) {
            builder.abilities(new ModConfig.AbilityConfigs(
                    bane, chill, decay, hex, hellfire, vitriol, siphon, thorns,
                    ward, frenzy, wraith, blight, rupture, combust, bequest));
        }
        return builder.build();
    }
}
