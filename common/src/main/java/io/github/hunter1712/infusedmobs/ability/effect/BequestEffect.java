package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.Rolled;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Converts nearby vanilla mobs into Cinder-tiered mobs carrying the dead mob's
 * abilities. Mirrors {@link SplitEffect}: the Ability pool registers, this module hits.
 * <p>
 * Bequest is consumed by the dead mob and never migrates: its non-Bequest
 * abilities are handed out one per convert, in rolled order, to eligible
 * vanilla mobs within range. Each convert receives exactly one ability
 * (Cinder's cap) and is persisted so it keeps its tier across reloads.
 * <p>
 * The pure conversion plan behind {@link #apply} is
 * {@link #planConversions(List, List, Set, Predicate)}: plain
 * data, no Minecraft bootstrap, unit-tested directly.
 */
public final class BequestEffect {

    /** Fixed heir-search radius — decoupled from Combust tuning on purpose. */
    private static final double HEIR_RADIUS = 8.0;

    /** One Bequest conversion: ally index gains one ability id. */
    public record Conversion(int allyIndex, String abilityId) {}

    /** A plain-data snapshot of a nearby mob, for the conversion plan. */
    public record MobCandidate(String category, boolean tiered, boolean splitCopy, boolean blacklisted) {}

    private BequestEffect() {}

    /**
     * Converts nearby vanilla mobs into Cinder-tiered mobs. Does nothing
     * off-server or when the dead mob has no transferable ability. The
     * Gamerule Gate is owned by the death dispatch, not here.
     *
     * @param mob the dying mob
     */
    public static void apply(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return;

        List<String> deadIds = MobTierManager.abilityIdsOf(mob);

        List<Mob> allies = new ArrayList<>();
        for (var entity : level.getEntities(mob, mob.getBoundingBox().inflate(HEIR_RADIUS))) {
            if (!(entity instanceof Mob ally) || ally == mob || !ally.isAlive()) continue;
            if (ally.distanceTo(mob) > HEIR_RADIUS) continue;
            allies.add(ally);
        }
        allies.sort(Comparator.comparingDouble(a -> a.distanceTo(mob)));

        ModConfig.Instance config = ModConfig.get();
        List<MobCandidate> candidates = new ArrayList<>();
        for (Mob ally : allies) {
            Rolled roll = MobTierManager.rollOf(ally);
            candidates.add(new MobCandidate(
                    ally.getType().getCategory().name(),
                    roll instanceof Rolled.Tiered,
                    roll instanceof Rolled.Split,
                    config.isMobBlacklisted(Platform.hooks().entityKey(ally.getType()))
            ));
        }

        Set<String> knownIds = Set.copyOf(AbilityRegistry.getAllAbilityIds());
        for (Conversion conversion : planConversions(
                deadIds, candidates, knownIds,
                AbilityRegistry.eligibleFor(AbilityRegistry.Recipient.CONVERSION, config))) {
            Mob ally = allies.get(conversion.allyIndex());
            var ability = AbilityRegistry.getById(conversion.abilityId());
            if (ability == null) continue;
            MobTierManager.assignSpecificTier(ally, MobTier.CINDER, List.of(ability));
        }
    }

    /**
     * Pure conversion plan behind {@link #apply}: selects the dead mob's
     * transferable (still registered and eligible under the supplied rule —
     * production passes the pool's CONVERSION eligibility, which excludes
     * Bequest) abilities, then hands them out one at a time to each eligible ally —
     * not already tiered, not a split copy, a hostile monster, not
     * blacklisted — nearest first. Each ally receives at most one ability
     * (Cinder's cap); once the dead mob's abilities are exhausted the
     * remaining allies stay vanilla.
     *
     * @param deadIds    the dead mob's persisted ability ids
     * @param allies     nearby mobs, pre-sorted nearest first
     * @param knownIds   ids currently registered in the Ability pool
     * @param eligible  the conversion eligibility rule — grantable plus the
     *                  pool's CONVERSION exclusions (production passes
     *                  {@code AbilityRegistry.eligibleFor(CONVERSION, config)})
     * @return one conversion per ally that receives an ability, in ally order
     */
    static List<Conversion> planConversions(List<String> deadIds, List<MobCandidate> allies,
                                            Set<String> knownIds, Predicate<String> eligible) {
        // Eligibility (incl. "Bequest never migrates") is the supplied rule —
        // the pool owns it per recipient kind, this plan only applies it.
        List<String> transferable = deadIds.stream()
                .filter(knownIds::contains)
                .filter(eligible)
                .distinct()
                .toList();
        if (transferable.isEmpty()) return List.of();

        List<Conversion> conversions = new ArrayList<>();
        int abilityIndex = 0;
        for (int i = 0; i < allies.size(); i++) {
            MobCandidate ally = allies.get(i);
            if (ally.tiered()) continue;
            if (ally.splitCopy()) continue;
            if (!MobCategory.MONSTER.name().equals(ally.category())) continue;
            if (ally.blacklisted()) continue;
            if (abilityIndex >= transferable.size()) continue;  // exhausted — no ability left to give
            conversions.add(new Conversion(i, transferable.get(abilityIndex++)));
        }
        return conversions;
    }
}
