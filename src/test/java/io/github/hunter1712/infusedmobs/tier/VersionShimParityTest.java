package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TestAbilities;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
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

        Platform.hooks().hurtEntity(null, null, null, 4.0f);

        assertEquals(1, fake.hurtEntityCalls,
                "explosion damage diverged through the seam");
    }

    // ========================================
    // 7. HURT trigger — blocked fires nothing
    // ========================================

    // ========================================
    // 8. Persistence hooks through the seam
    // ========================================

    @Test
    void persistenceHooksThroughSeam() {
        FakePlatform factorySide = new FakePlatform();
        FakePlatform functionSide = new FakePlatform();

        var tieredMob = FakePlatform.testMob(UUID.randomUUID());
        var splitMob = FakePlatform.testMob(UUID.randomUUID());
        var plainMob = FakePlatform.testMob(UUID.randomUUID());
        var tiered = new Rolled.Tiered(MobTier.DOOM, List.of("bane", "rupture"));
        var split = new Rolled.Split(MobTier.SHADE, List.of("siphon"));
        var nothing = new Rolled.Nothing();

        factorySide.storeRoll(tieredMob, tiered);
        factorySide.storeRoll(splitMob, split);
        factorySide.storeRoll(plainMob, nothing);

        // The second mechanic starts empty: stores are independent.
        assertNull(functionSide.loadRoll(tieredMob),
                "persistence stores must stay independent per mechanic");
        functionSide.storeRoll(tieredMob, tiered);
        functionSide.storeRoll(splitMob, split);
        functionSide.storeRoll(plainMob, nothing);

        for (FakePlatform fake : List.of(factorySide, functionSide)) {
            assertEquals(tiered, fake.loadRoll(tieredMob),
                    "tiered persistence diverged through the seam");
            assertEquals(split, fake.loadRoll(splitMob),
                    "split persistence diverged through the seam");
            assertEquals(nothing, fake.loadRoll(plainMob),
                    "legacy nothing persistence diverged through the seam");

            fake.clearRoll(tieredMob);
            assertNull(fake.loadRoll(tieredMob),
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
    // 9. Common mixins stay wired (metadata has no behavioural seam)
    // ========================================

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
    void clientHoverMixinStaysWired() throws Exception {
        // The dedicated-server smoke never applies the client section, so a
        // descriptor/target/cancellable drift here is a client launch crash
        // CI cannot see (required mixins fail hard). Pin all three, loading
        // the client class from the test classpath.
        Class<?> hoverMixin;
        try {
            hoverMixin = Class.forName(
                    "io.github.hunter1712.infusedmobs.mixin.HoverNameTagMixin");
        } catch (ClassNotFoundException missing) {
            throw new AssertionError(
                    "HoverNameTagMixin missing from classpath — client wiring diverged", missing);
        }
        // @Mixin is not runtime-retained, so pin the target through the
        // class bytes (the annotation value is a class constant).
        String classBytes;
        try (var in = hoverMixin.getResourceAsStream(
                "/io/github/hunter1712/infusedmobs/mixin/HoverNameTagMixin.class")) {
            assertNotNull(in, "hover mixin class bytes must be on the classpath");
            classBytes = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
        }
        assertTrue(classBytes.contains("net/minecraft/client/renderer/entity/LivingEntityRenderer"),
                "hover mixin must target LivingEntityRenderer (shouldShowName lives there)");
        // Mixin rejects direct references to mixin-package classes at runtime
        // (IllegalClassLoadError on first shouldShowName) — the shared body
        // must stay outside .mixin.
        assertTrue(classBytes.contains("infusedmobs/client/HoverNameTagLogic"),
                "hover logic must live outside the mixin package");
        assertTrue(!classBytes.contains("infusedmobs/mixin/HoverNameTagLogic"),
                "hover mixin must not reference a mixin-package class directly");

        boolean foundHover = false;
        for (Method m : hoverMixin.getDeclaredMethods()) {
            Inject inject = m.getAnnotation(Inject.class);
            if (inject != null && inject.method().length > 0
                    && inject.method()[0].equals(
                            "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z")) {
                foundHover = true;
                assertEquals("RETURN", inject.at()[0].value(),
                        "hover mixin must override the vanilla result at RETURN");
                assertTrue(inject.cancellable(),
                        "hover mixin must be cancellable to override shouldShowName");
            }
        }
        assertTrue(foundHover,
                "client hover mixin diverged from shouldShowName descriptor");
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
