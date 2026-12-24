package io.github.hunter1712.infusedmobs.ability;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.test.IsolatedState;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the Ability Blacklist at the draw seam: a disabled Ability is never
 * newly acquired by a natural roll or a Rupture split copy, while the seeded
 * draw core stays pure and unknown disabled ids stay harmless.
 */
@ExtendWith(IsolatedState.class)
class DisabledAbilityDrawTest {

    private static void registerAll() {
        for (String id : List.of("bane", "chill", "ward")) {
            TestAbilities.register(id, TriggerType.HURT);
        }
        // The fixture declares its own exclusions; production parity is
        // pinned by BequestDrawTest/AbilityRegistryTest via registerAll().
        TestAbilities.register(AbilityRegistry.RUPTURE_ID, TriggerType.DEATH,
                java.util.Set.of(AbilityRegistry.Recipient.SPLIT_COPY));
        TestAbilities.register(AbilityRegistry.BEQUEST_ID, TriggerType.DEATH,
                java.util.Set.of(AbilityRegistry.Recipient.NATURAL_CINDER,
                        AbilityRegistry.Recipient.SPLIT_COPY,
                        AbilityRegistry.Recipient.CONVERSION));
    }

    private static ModConfig.Instance config(String... disabled) {
        return ModConfig.Instance.defaults().toBuilder().disabledAbilities(List.of(disabled)).build();
    }

    @Test
    void seededDrawNeverContainsDisabledAbility() {
        registerAll();
        ModConfig.Instance config = config("bane");

        for (long seed = 0; seed < 50; seed++) {
            List<Ability> drawn = AbilityRegistry.draw(
                    AbilityRegistry.Recipient.NATURAL_HIGHER, 4, new Random(seed), config);
            assertTrue(drawn.stream().noneMatch(a -> a.id().equals("bane")),
                    "seed " + seed + " drew a disabled ability");
        }
    }

    @Test
    void everyTierNeverDrawsDisabledAbility() {
        registerAll();
        ModConfig.Instance config = config("ward");

        for (MobTier tier : MobTier.values()) {
            for (int i = 0; i < 25; i++) {
                List<Ability> drawn = MobTierManager.drawTierAbilities(tier, 4, config);
                assertTrue(drawn.stream().noneMatch(a -> a.id().equals("ward")),
                        tier + " drew a disabled ability");
            }
        }
    }

    @Test
    void splitCopyNeverDrawsDisabledAbility() {
        registerAll();
        ModConfig.Instance config = config("combust", "bane");

        for (int i = 0; i < 40; i++) {
            List<Ability> drawn = AbilityRegistry.draw(AbilityRegistry.Recipient.SPLIT_COPY, 1, config);
            assertTrue(drawn.stream().noneMatch(a -> a.id().equals("bane")));
            assertTrue(drawn.stream().noneMatch(a -> a.id().equals(AbilityRegistry.RUPTURE_ID)));
            assertTrue(drawn.stream().noneMatch(a -> a.id().equals(AbilityRegistry.BEQUEST_ID)));
        }
    }

    @Test
    void grantRuleMatchesWhatTheDrawActuallyExcludes() {
        registerAll();
        ModConfig.Instance config = config("bane", "ward");

        java.util.function.Predicate<String> grantable = AbilityRegistry.grantable(config);
        for (long seed = 0; seed < 20; seed++) {
            List<Ability> drawn = AbilityRegistry.draw(
                    AbilityRegistry.Recipient.NATURAL_HIGHER, 5, new Random(seed), config);
            assertTrue(drawn.stream().allMatch(a -> grantable.test(a.id())),
                    "seed " + seed + " drew an id the shared grant rule rejects");
        }
    }

    @Test
    void unknownDisabledIdIsHarmless() {
        registerAll();
        ModConfig.Instance config = config("does-not-exist");

        assertEquals(4, AbilityRegistry.draw(
                AbilityRegistry.Recipient.NATURAL_HIGHER, 4, new Random(1), config).size());
    }

    @Test
    void fullyTrimmedPoolYieldsShortDrawNotAnException() {
        registerAll();
        ModConfig.Instance config = config("bane", "chill", "ward", "rupture", "bequest");

        assertTrue(MobTierManager.drawTierAbilities(MobTier.CINDER, 2, config).isEmpty());
        assertTrue(AbilityRegistry.draw(AbilityRegistry.Recipient.SPLIT_COPY, 1, config).isEmpty());
    }

    @Test
    void checkAndDrawObserveTheOneConfigSnapshotPassed() {
        // The count-then-draw race (spec 033): eligibility and draw are one
        // door evaluated against the single snapshot the caller captured —
        // a different snapshot would give a different count and draw.
        registerAll();
        ModConfig.Instance strict = config("bane", "chill");
        ModConfig.Instance lenient = config();

        assertEquals(AbilityRegistry.eligibleCount(AbilityRegistry.Recipient.NATURAL_HIGHER, strict) + 2,
                AbilityRegistry.eligibleCount(AbilityRegistry.Recipient.NATURAL_HIGHER, lenient),
                "sanity: snapshots differ only by the two disabled ids");
        for (long seed = 0; seed < 20; seed++) {
            List<Ability> drawn = AbilityRegistry.draw(
                    AbilityRegistry.Recipient.NATURAL_HIGHER, 6, new Random(seed), strict);
            assertTrue(drawn.stream().noneMatch(a -> a.id().equals("bane") || a.id().equals("chill")),
                    "seed " + seed + " drew against another config than the one passed");
        }
    }
}
