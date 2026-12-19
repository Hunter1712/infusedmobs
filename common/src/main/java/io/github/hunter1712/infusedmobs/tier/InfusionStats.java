package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.ModConfig;

/**
 * Single stat decisions behind the Infusion seam.
 *
 * <p>Tier assignment, Rupture split copies, and the XP mixin all share one
 * rule: a split copy carries its parent Tier's stats and rewards.
 */
public final class InfusionStats {

    private InfusionStats() {}

    /**
     * XP multiplier for a mob: the Tier's configured multiplier, or the
     * Cinder multiplier for a Tier-less legacy split copy. While gated,
     * powered mobs pay vanilla XP.
     */
    public static double xpMultiplier(MobTier tier, boolean splitCopy, boolean gateActive,
                                      ModConfig.Instance config) {
        if (!gateActive) return 1.0;
        if (tier != null) return config.forTier(tier).xpMultiplier();
        if (splitCopy) return config.forTier(MobTier.CINDER).xpMultiplier();
        return 1.0;
    }
}
