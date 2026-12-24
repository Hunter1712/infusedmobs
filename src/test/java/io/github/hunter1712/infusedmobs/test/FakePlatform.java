package io.github.hunter1712.infusedmobs.test;

import io.github.hunter1712.infusedmobs.ability.EffectToken;
import io.github.hunter1712.infusedmobs.platform.WorldIdArgument;
import io.github.hunter1712.infusedmobs.tier.Rolled;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * In-memory fake behind the platform seam for executed conformance tests.
 * <p>
 * Every method tolerates null Minecraft objects so the suite stays hermetic
 * without a running game: dimension identity is fixed, spawns record calls,
 * effect tokens record applications, combat helpers record calls, and
 * persistence is an isolated identity map keyed by mob, mirroring the
 * entity-side roll storage.
 */
public final class FakePlatform implements PlatformHooks {

    /** Fixed dimension id returned regardless of level (may be null). */
    public String dimensionId = "minecraft:overworld";

    /** Recorded calls for spawn/combat conformance. */
    public int spawnCalls;
    public SpawnKind lastSpawnKind;
    public int finalizeSpawnCalls;
    public SpawnKind lastFinalizeKind;
    public int hurtApplications;
    public int tickApplications;
    public int damageArmorCalls;
    public int hurtEntityCalls;

    /** Number of suggestion handlers wrapped by the adapter. */
    public int suggestionWraps;

    private final Map<Mob, Rolled> rolls = new IdentityHashMap<>();
    private final Set<Mob> plainStamps =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** Records token applications without touching Minecraft state. */
    public final class FakeToken implements EffectToken {
        public final String name;

        FakeToken(String name) {
            this.name = name;
        }

        @Override
        public void applyHurt(LivingEntity target, int duration, int amplifier) {
            hurtApplications++;
        }

        @Override
        public void applyTick(LivingEntity mob, int duration, int amplifier) {
            tickApplications++;
        }
    }

    @Override
    public String dimensionId(ServerLevel level) {
        return dimensionId;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Entity> T spawn(EntityType<T> type, ServerLevel level, SpawnKind kind) {
        spawnCalls++;
        lastSpawnKind = kind;
        return null;
    }

    @Override
    public void finalizeSpawn(Mob mob, ServerLevel level, SpawnKind kind) {
        finalizeSpawnCalls++;
        lastFinalizeKind = kind;
    }

    @Override
    public String entityKey(EntityType<?> type) {
        return null;
    }

    @Override
    public EntityType<?> defaultEntity() {
        return null;
    }

    @Override
    public Predicate<CommandSourceStack> gamemasterPermission() {
        return src -> true;
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> worldIdArgument(WorldIdArgument argument) {
        return null;
    }

    // worldIdFromCommand inherited: the shared default expands via
    // stringValue() above, exactly as the real adapters now behave.

    @Override
    public EntityType<?> entityTypeFromCommand(CommandContext<CommandSourceStack> ctx, String name)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return null;
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> wordArgument(String name) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.word());
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> greedyArgument(String name) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.greedyString());
    }

    @Override
    public String stringValue(CommandContext<CommandSourceStack> ctx, String name) {
        return name;
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> entityArgument(String name,
                                                                        Object buildContext) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.string());
    }

    @Override
    public SuggestionProvider<CommandSourceStack> suggestion(SuggestionHandler handler) {
        suggestionWraps++;
        return (ctx, builder) -> handler.suggest(builder, null, null);
    }

    @Override
    public EffectToken effectToken(String id) {
        // Mirrors the real adapters' fail-fast contract: known ids only.
        return switch (id) {
            case "slowness", "resistance", "strength", "speed",
                    "poison", "wither", "weakness", "regeneration" -> new FakeToken(id);
            case null, default -> throw new IllegalArgumentException("Unknown effect id: '" + id + "'");
        };
    }

    @Override
    public Holder<MobEffect> effectHolder(String id) {
        // Unreachable: the fake overrides effectToken() with recording tokens.
        throw new UnsupportedOperationException("fake overrides effectToken()");
    }

    @Override
    public void hurtEntity(LivingEntity living, ServerLevel level, DamageSource source, float amount) {
        hurtEntityCalls++;
    }

    @Override
    public void damageArmor(ServerPlayer player, ServerLevel level, int amount) {
        damageArmorCalls++;
    }

    @Override
    public void clearLegacyRoll(ServerLevel level, UUID uuid) {
        // Legacy central store is not modelled by the fake (rolls are
        // entity-side only); nothing to clear.
    }

    @Override
    public AttachmentType<Rolled> rolledType() {
        // Unreachable: the fake owns its roll map below instead of attached data.
        throw new UnsupportedOperationException("fake overrides the roll operations");
    }

    @Override
    public Rolled loadRoll(Mob mob) {
        return mob == null ? null : rolls.get(mob);
    }

    @Override
    public void storeRoll(Mob mob, Rolled rolled) {
        rolls.put(mob, rolled);
    }

    @Override
    public void clearRoll(Mob mob) {
        rolls.remove(mob);
    }

    /** Mob stand-in carrying only an id; allocated without a constructor (needs Entity <clinit>, i.e. one-time bootstrap). */
    private static final class TestMob extends Mob {
        UUID id;

        TestMob() {
            super(null, null);
        }

        @Override
        public UUID getUUID() {
            return id;
        }
    }

    private static final sun.misc.Unsafe UNSAFE = unsafe();

    private static sun.misc.Unsafe unsafe() {
        try {
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (sun.misc.Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean bootstrapped;

    /** One-time bootstrap so Mob allocation can initialise Entity state, wherever a test allocates first. */
    private static void bootstrapOnce() {
        if (bootstrapped) return;
        bootstrapped = true;
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A Mob instance with the given UUID and no other state, for seam tests. */
    public static Mob testMob(UUID id) {
        bootstrapOnce();
        try {
            TestMob mob = (TestMob) UNSAFE.allocateInstance(TestMob.class);
            mob.id = id;
            return mob;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public AttachmentType<Boolean> plainStampType() {
        // Unreachable: the fake owns its stamp set below instead of attached data.
        throw new UnsupportedOperationException("fake overrides the plain-stamp operations");
    }

    @Override
    public boolean hasPlainStamp(Mob mob) {
        return plainStamps.contains(mob);
    }

    @Override
    public void markPlain(Mob mob) {
        plainStamps.add(mob);
    }

    @Override
    public void clearPlainStamp(Mob mob) {
        plainStamps.remove(mob);
    }
}
