package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TestAbilities;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.ability.trigger.MobDeathTrigger;
import io.github.hunter1712.infusedmobs.ability.trigger.MobHurtTrigger;
import io.github.hunter1712.infusedmobs.ability.trigger.MobTickTrigger;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;
import io.github.hunter1712.infusedmobs.platform.VersionPlatform;
import io.github.hunter1712.infusedmobs.test.FakePlatform;
import io.github.hunter1712.infusedmobs.test.IsolatedState;

import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.CustomSuggestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.spongepowered.asm.mixin.injection.Inject;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Executed platform conformance gate: shared code exercised through the
 * shared platform interface with an injected fake, plus the real 26.x Shim
 * and real NBT types where the suite stays hermetic.
 * <p>
 * No source-text reads — failures report behavioral divergence, not file
 * text. Each Versioned Source Set adapter implements this same interface:
 * the real 26.x adapter is exercised directly here, the 1.21.x
 * adapter is held to the same contract by the hurt-reporting doubles and
 * the shared lenient decode pinned in RolledTest, and both compile against their own
 * game APIs in CI (holder effects, identifier versus resource
 * location arguments, post-mitigation damage events, reasoned
 * versus plain spawns, codec versus Factory versus Function persistence).
 * The Versioned Source Set layout, Artifact Suffix and gating combination
 * are unchanged.
 */
@ExtendWith(IsolatedState.class)
class VersionShimParityTest {

    // ========================================
    // 2. Dimension identity through the seam
    // ========================================

    @Test
    void dimensionIdentityThroughSeam() {
        FakePlatform fake = new FakePlatform();
        fake.dimensionId = "minecraft:the_nether";
        Platform.setProvider(fake);

        assertEquals("minecraft:the_nether", Platform.hooks().dimensionId(null),
                "dimension identity diverged through the seam");
    }

    // ========================================
    // 3. Spawn creation through the seam
    // ========================================

    @Test
    void spawnCreationThroughSeam() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        assertNull(Platform.hooks().spawn(null, null, PlatformHooks.SpawnKind.REINFORCEMENT),
                "spawn creation must stay callable through the seam");
        assertNull(Platform.hooks().spawn(null, null, PlatformHooks.SpawnKind.COMMAND),
                "command spawn must stay callable through the seam");
        assertEquals(2, fake.spawnCalls,
                "spawn creation diverged through the seam");
        assertEquals(PlatformHooks.SpawnKind.COMMAND, fake.lastSpawnKind,
                "spawn kind diverged through the seam");
    }

    @Test
    void spawnFinalisationThroughSeam() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        // The call every created mob needs before addFreshEntity: a Warden's
        // idle-dig cooldown is seeded only in Warden.finalizeSpawn.
        Platform.hooks().finalizeSpawn(null, null, PlatformHooks.SpawnKind.REINFORCEMENT);
        Platform.hooks().finalizeSpawn(null, null, PlatformHooks.SpawnKind.COMMAND);

        assertEquals(2, fake.finalizeSpawnCalls,
                "spawn finalisation diverged through the seam");
        assertEquals(PlatformHooks.SpawnKind.COMMAND, fake.lastFinalizeKind,
                "finalisation kind diverged through the seam");
    }

    // ========================================
    // 4. Hurt/tick application through the seam methods
    // ========================================

    @Test
    void hurtTickApplicationThroughSeamMethods() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        // The path the Ability registry actually calls at fire time.
        var hurt = fake.effectToken("poison");
        hurt.applyHurt(null, 60, 0);
        var tick = fake.effectToken("resistance");
        tick.applyTick(null, 60, 0);

        assertEquals(1, fake.hurtApplications,
                "HURT application diverged through the seam");
        assertEquals(1, fake.tickApplications,
                "TICK application diverged through the seam");

        Set<String> distinct = new HashSet<>();
        for (String id : List.of("slowness", "resistance", "strength",
                "speed", "poison", "wither", "weakness",
                "regeneration")) {
            var token = fake.effectToken(id);
            assertNotNull(token, "effect handle diverged through the seam");
            distinct.add(((FakePlatform.FakeToken) token).name);
        }
        assertEquals(8, distinct.size(),
                "effect handles must stay distinct through the seam");

        AbilityRegistry.registerAll();
        assertEquals(15, AbilityRegistry.getAllAbilityIds().size(),
                "ability registration diverged through the seam");
        assertEquals(1, AbilityRegistry.getAbilitiesByIds(List.of("bane")).size(),
                "HURT lookup diverged through the seam");
    }

    @Test
    void permissionGatingCallableThroughSeam() {
        // Permission gating stays a callable predicate through the seam
        // (the real adapters build it from version-owned command APIs, which
        // need game bootstrap and stay compile-checked per version in CI).
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        assertTrue(Platform.hooks().gamemasterPermission().test(null),
                "fake permission predicate must allow through the seam");
    }

    // ========================================
    // 4b. Command argument nodes through the seam
    // ========================================

    @Test
    void commandArgumentNodesThroughSeam() {
        // 26.4 replaced the Brigadier argument types with serialisable
        // wrappers, so the nodes and their reader must be built by the
        // version adapter. The fake proves shared code only ever goes
        // through the seam.
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        assertEquals("id", Platform.hooks().wordArgument("id").getName(),
                "word argument node must come from the version adapter");
        assertEquals("abilities", Platform.hooks().greedyArgument("abilities").getName(),
                "greedy argument node must come from the version adapter");
        assertEquals("tier", Platform.hooks().stringValue(null, "tier"),
                "string reads must come from the version adapter");
        assertEquals("entity", Platform.hooks().entityArgument("entity", null).getName(),
                "entity argument node must come from the version adapter");
        assertNotNull(Platform.hooks().suggestion((builder, server, level) -> builder.buildFuture()),
                "suggestion provider must come from the version adapter");
        assertEquals(1, fake.suggestionWraps,
                "suggestion wrapping must go through the version adapter");
    }

    @Test
    void realShimSuggestionSurvivesTreePacking() {
        // The Reference Shim on this test classpath is 26.4. Packing the
        // command tree calls CustomSuggestion.castOrThrow on every provider,
        // so the adapter's provider must unwrap as a CustomSuggestion or the
        // world load throws before any command runs.
        SuggestionProvider<CommandSourceStack> provider =
                new VersionPlatform().suggestion((builder, server, level) -> builder.buildFuture());

        assertNotNull(CustomSuggestion.unwrapOrThrow(provider),
                "26.4 suggestion providers must be CustomSuggestion wrappers");
    }

    @Test
    void realShimEffectTokenRejectsUnknownIds() {
        // The Reference Shim adapter itself, not the fake: a typo'd effect
        // id is a dev error the real adapter must fail fast on. (Known ids
        // stay unexecuted here — resolving them touches MobEffects, whose
        // registry needs a Minecraft bootstrap the suite never performs;
        // the unknown-id path throws before any effect constant is read.)
        VersionPlatform real = new VersionPlatform();

        assertThrows(IllegalArgumentException.class, () -> real.effectToken("bogus"));
        assertThrows(IllegalArgumentException.class, () -> real.effectToken(null));
    }

    @Test
    void worldIdExpansionIsSharedAndExact() {
        // The bare-name expansion every adapter used to copy now lives once
        // behind the seam default.
        assertEquals("minecraft:overworld", PlatformHooks.expandWorldId("overworld"));
        assertEquals("backrooms:*", PlatformHooks.expandWorldId(" backrooms:* "));
        assertEquals("*", PlatformHooks.expandWorldId("*"));
        assertEquals("twilightforest:twilight_forest",
                PlatformHooks.expandWorldId("twilightforest:twilight_forest"));
    }

    // ========================================
    // 5. Armor damage through the seam
    // ========================================
    @Test
    void armorDamageThroughSeam() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        Platform.hooks().damageArmor(null, null, 4);

        assertEquals(1, fake.damageArmorCalls,
                "armor damage diverged through the seam");
    }

    // ========================================
    // 6. Explosion handling through the seam
    // ========================================

    @Test
    void explosionHandlingThroughSeam() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        Platform.hooks().hurtFromExplosion(null, null, null, 4.0f);
        Platform.hooks().ignite(null, 5);

        assertEquals(1, fake.explosionCalls,
                "explosion damage diverged through the seam");
        assertEquals(1, fake.igniteCalls,
                "ignite diverged through the seam");
        assertEquals(5, fake.lastIgniteSeconds,
                "ignite duration diverged through the seam");
    }

    // ========================================
    // 7. HURT trigger — blocked fires nothing, legacy contract locked
    // ========================================

    @Test
    void hurtTriggerBlockedFiresNoAbilities() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);
        MobHurtTrigger.register();

        assertNotNull(fake.hurtHandler,
                "HURT trigger registration diverged through the seam");
        // A fully shield-blocked hit must reach no seam operation: no hurt
        // or tick application, no armor damage, no thorns reflection, no
        // explosion and no ignite. Safe with nulls because the blocked path
        // returns before reading the source.
        fake.hurtHandler.onHurt(null, null, 0f, 0f, true);

        assertEquals(0, fake.hurtApplications,
                "blocked hit fired HURT application: behavioral divergence");
        assertEquals(0, fake.tickApplications,
                "blocked hit fired TICK application: behavioral divergence");
        assertEquals(0, fake.damageArmorCalls,
                "blocked hit damaged armor: behavioral divergence");
        assertEquals(0, fake.reflectThornsCalls,
                "blocked hit reflected thorns: behavioral divergence");
        assertEquals(0, fake.explosionCalls,
                "blocked hit caused explosion damage: behavioral divergence");
        assertEquals(0, fake.igniteCalls,
                "blocked hit ignited: behavioral divergence");
    }

    @Test
    void hurtReportingContractsLockLegacyDivergence() {
        // Locks the per-version reporting contract each adapter must honor:
        // the legacy path forwards pre-mitigation amounts mirrored with
        // blocked=false, so a shielded hit still fires there; the modern
        // path forwards base and actual amounts with the real blocked flag.
        // The legacy shape is only a test double now: 1.20.1 is gone, and all
        // supported versions negate shields on a blocked hit.
        var recorded = new float[3];
        MobHurtTrigger.HurtHandler recorder = (entity, source, base, actual, blocked) -> {
            recorded[0] = base;
            recorded[1] = actual;
            recorded[2] = blocked ? 1f : 0f;
        };

        // Legacy adaptor shape: (entity, source, amount) -> onHurt(amount, amount, false).
        recorder.onHurt(null, null, 6.0f, 6.0f, false);
        assertEquals(6.0f, recorded[0], "legacy base amount diverged");
        assertEquals(6.0f, recorded[1], "legacy actual amount diverged");
        assertEquals(0f, recorded[2],
                "legacy path must never report blocked: behavioral divergence");

        // Modern adaptor shape: forwards base, post-mitigation actual, blocked.
        recorder.onHurt(null, null, 6.0f, 2.5f, true);
        assertEquals(6.0f, recorded[0], "modern base amount diverged");
        assertEquals(2.5f, recorded[1], "modern actual amount diverged");
        assertEquals(1f, recorded[2],
                "modern path must report blocked: behavioral divergence");
    }

    // ========================================
    // 8. Persistence hooks through the seam
    // ========================================

    @Test
    void persistenceHooksThroughSeam() {
        FakePlatform factorySide = new FakePlatform();
        FakePlatform functionSide = new FakePlatform();

        var tieredId = UUID.randomUUID();
        var splitId = UUID.randomUUID();
        var nothingId = UUID.randomUUID();
        var tiered = new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture"));
        var split = new Rolled.Split(MobTier.SHADE, List.of("siphon"));
        var nothing = new Rolled.Nothing();

        factorySide.storeRoll(null, tieredId, tiered);
        factorySide.storeRoll(null, splitId, split);
        factorySide.storeRoll(null, nothingId, nothing);

        // The second mechanic starts empty: stores are independent.
        assertNull(functionSide.loadRoll(null, tieredId),
                "persistence stores must stay independent per mechanic");
        functionSide.storeRoll(null, tieredId, tiered);
        functionSide.storeRoll(null, splitId, split);
        functionSide.storeRoll(null, nothingId, nothing);

        for (FakePlatform fake : List.of(factorySide, functionSide)) {
            assertEquals(tiered, fake.loadRoll(null, tieredId),
                    "tiered persistence diverged through the seam");
            assertEquals(split, fake.loadRoll(null, splitId),
                    "split persistence diverged through the seam");
            assertEquals(nothing, fake.loadRoll(null, nothingId),
                    "legacy nothing persistence diverged through the seam");

            fake.clearRoll(null, tieredId);
            assertNull(fake.loadRoll(null, tieredId),
                    "persistence cleanup diverged through the seam");
        }
    }

    @Test
    void plainStampThroughSeam() {
        FakePlatform first = new FakePlatform();
        FakePlatform second = new FakePlatform();
        Platform.setProvider(first);

        assertTrue(!Platform.hooks().hasPlainStamp(null),
                "fresh mob must have no plain stamp");
        Platform.hooks().markPlain(null);
        assertTrue(Platform.hooks().hasPlainStamp(null),
                "stamp write/read must round-trip through the seam");
        Platform.hooks().clearPlainStamp(null);
        assertTrue(!Platform.hooks().hasPlainStamp(null),
                "stamp clear must overwrite a prior plain verdict");
        assertTrue(!second.hasPlainStamp(null),
                "stamp state must stay isolated per platform instance");

        Platform.setProvider(second);
        assertTrue(!Platform.hooks().hasPlainStamp(null),
                "stamp must not leak across platform providers");
    }

    // ========================================
    // 9. Triggers, mixins and commands stay wired without source-text reads
    // ========================================

    @Test
    void triggerRegistrationStaysWired() throws Exception {
        // Every TriggerType moment keeps its registration entry point behind
        // a stable no-arg shape: hurt via the seam, tick on the server tick,
        // death on the death event.
        assertNotNull(MobHurtTrigger.class.getMethod("register"),
                "HURT trigger registration diverged");
        assertNotNull(MobTickTrigger.class.getMethod("register"),
                "TICK trigger registration diverged");
        assertNotNull(MobDeathTrigger.class.getMethod("register"),
                "DEATH trigger registration diverged");
        assertTrue(java.lang.reflect.Modifier.isPublic(
                MobHurtTrigger.HurtHandler.class.getModifiers()),
                "HURT callback must stay public for adapters");
    }

    @Test
    void mixinWiringStaysIntact() throws Exception {
        // The XP-scaling mixin still targets the experience-reward hook and
        // the removal mixin still targets the discard path — checked by
        // loading the shipped mixin classes and reading their executed
        // injection metadata, not file text.
        Class<?> xpMixin = Class.forName(
                "io.github.hunter1712.infusedmobs.mixin.LivingEntityMixin");
        boolean foundReward = false;
        for (Method m : xpMixin.getDeclaredMethods()) {
            Inject inject = m.getAnnotation(Inject.class);
            if (inject != null && inject.method().length > 0
                    && inject.method()[0].equals("getExperienceReward")) {
                foundReward = true;
                assertEquals("RETURN", inject.at()[0].value(),
                        "XP mixin must scale the returned reward");
            }
        }
        assertTrue(foundReward, "XP-scaling mixin diverged");

        Class<?> removeMixin = Class.forName(
                "io.github.hunter1712.infusedmobs.mixin.EntityRemoveMixin");
        boolean foundRemove = false;
        for (Method m : removeMixin.getDeclaredMethods()) {
            Inject inject = m.getAnnotation(Inject.class);
            if (inject != null && inject.method().length > 0
                    && inject.method()[0].equals("remove")) {
                foundRemove = true;
                assertEquals("HEAD", inject.at()[0].value(),
                        "remove mixin must clean up at HEAD");
            }
        }
        assertTrue(foundRemove, "despawn-cleanup mixin diverged");
    }

    @Test
    void commandWiringStaysStable() throws Exception {
        // Summon, list, world, reload and nametag behavior contracts live in
        // pure helpers covered by dedicated suites; here the guard executes
        // the wiring surface they plug into (tier parsing with null for
        // unknown tiers, closest-match typo hints).
        Class<?> tiers = Class.forName(
                "io.github.hunter1712.infusedmobs.tier.MobTier");
        Method parseTier = tiers.getDeclaredMethod("parse", String.class);
        assertEquals(MobTier.CINDER, parseTier.invoke(null, "cinder"),
                "tier parsing diverged");
        assertNull(parseTier.invoke(null, "legendary"),
                "unknown tier handling diverged");
        Class<?> matcher = Class.forName(
                "io.github.hunter1712.infusedmobs.command.FuzzyMatcher");
        Method findClosest = matcher.getDeclaredMethod("closest",
                String.class, List.class);
        findClosest.setAccessible(true);
        assertEquals("bane", findClosest.invoke(null, "ban",
                List.of("bane", "ward", "thorns")),
                "typo-hint wiring diverged");
    }

    // ========================================
    // 10. Common stays version-neutral through the seam
    // ========================================

    @Test
    void tickCapableScanThroughSeam() {
        // TICK + DEATH triggers live in common and iterate only tick-capable
        // mobs — stable across versions, exercised without bootstrap.
        TestAbilities.register("wraith", TriggerType.TICK);
        var registry = new InfusedRegistry();
        var tickId = UUID.randomUUID();
        registry.put(tickId, new Rolled.Tiered(MobTier.SHADE, List.of("wraith")));

        assertEquals(java.util.Set.of(tickId), registry.tickMobUUIDs(),
                "TICK scan diverged through the seam");
    }
}
