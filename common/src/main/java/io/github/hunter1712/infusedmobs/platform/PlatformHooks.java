package io.github.hunter1712.infusedmobs.platform;

import io.github.hunter1712.infusedmobs.ability.EffectToken;
import io.github.hunter1712.infusedmobs.ability.trigger.MobHurtTrigger;
import io.github.hunter1712.infusedmobs.tier.Rolled;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * Version-neutral seam for every call shared code makes into
 * version-divergent Minecraft or Fabric APIs.
 * <p>
 * One implementation per Versioned Source Set carries the divergent bodies;
 * shared code calls only this interface via {@link Platform#hooks()}.
 * Persistence mechanics and gamerule registration stay version-owned —
 * only the per-mob roll operations cross this seam.
 */
public interface PlatformHooks {

    /** Why an entity is spawned — Rupture split copies vs summon command. */
    enum SpawnKind {
        REINFORCEMENT,
        COMMAND
    }

    // ---- Dimension ----

    /** String form of the dimension id for gating checks. */
    String dimensionId(ServerLevel level);

    // ---- Spawn ----

    /**
     * Creates an entity in the level for the given reason (split-copy
     * reinforcement vs command summon).
     */
    <T extends Entity> T spawn(EntityType<T> type, ServerLevel level, SpawnKind kind);

    /**
     * Runs the mob's vanilla spawn finalisation for the same reason as
     * {@link #spawn}. Mobs seed spawn-time brain state here — a Warden's
     * idle-dig cooldown is set only in {@code Warden.finalizeSpawn} — so a
     * mob created through this seam must be finalised before it enters the
     * world, or it starts in the wrong brain activity.
     */
    void finalizeSpawn(Mob mob, ServerLevel level, SpawnKind kind);

    /** Registry key of an entity type as string, or null if unregistered. */
    String entityKey(EntityType<?> type);

    /** Default summon target, or null if missing from the registry. */
    EntityType<?> defaultEntity();

    // ---- Command arguments ----

    /** Permission predicate for gamemaster-level subcommands. */
    Predicate<CommandSourceStack> gamemasterPermission();

    /** Argument node for a world id or wildcard ({@code namespace:*}, {@code *}). */
    RequiredArgumentBuilder<CommandSourceStack, ?> worldIdArgument(WorldIdArgument argument);

    /**
     * Extracts the world id string from command context (bare names gain
     * {@code minecraft:}). The same {@link WorldIdArgument} used to register
     * the node is passed back here, so the two halves cannot drift.
     */
    String worldIdFromCommand(CommandContext<CommandSourceStack> ctx, WorldIdArgument argument);

    /**
     * Argument node for a single word ({@code ability id}, {@code tier}).
     * 26.4 replaced the Brigadier argument types with serialisable wrappers
     * ({@code StringArgument}), so the factory has to be version-owned.
     */
    RequiredArgumentBuilder<CommandSourceStack, ?> wordArgument(String name);

    /** Argument node for a greedy phrase (the ability list). */
    RequiredArgumentBuilder<CommandSourceStack, ?> greedyArgument(String name);

    /** Reads a string argument back out of a command context. */
    String stringValue(CommandContext<CommandSourceStack> ctx, String name);

    /**
     * Argument node for a registry-backed entity id. 26.4 dropped the
     * build context from {@code ResourceArgument#resource}; older versions
     * still need the one the registration callback carries, so the context
     * crosses opaquely and only the adapter knows its type.
     */
    RequiredArgumentBuilder<CommandSourceStack, ?> entityArgument(String name, Object buildContext);

    /**
     * Version-neutral tab-completion function. Older versions hand the
     * provider a {@code CommandSourceStack}; 26.4 hands it a
     * {@code SuggestionContext}, so shared code receives only the server and
     * level it needs.
     */
    @FunctionalInterface
    interface SuggestionHandler {
        CompletableFuture<Suggestions> suggest(
                SuggestionsBuilder builder, MinecraftServer server, ServerLevel level);
    }

    /**
     * Wraps a shared suggestion function in the version's provider. 26.4
     * only serialises {@code CustomSuggestion} wrappers — a plain lambda
     * crashes when the tree is packed for the client — so the adapter owns
     * the wrapper shape.
     */
    SuggestionProvider<CommandSourceStack> suggestion(SuggestionHandler handler);


    // ---- Status-effect tokens ----

    /**
     * Typed handle for a version-specific status effect: {@code "slowness"},
     * {@code "resistance"}, {@code "strength"}, {@code "speed"},
     * {@code "poison"}, {@code "wither"}, {@code "weakness"} or
     * {@code "regeneration"}. Fails fast on unknown ids — registration keys
     * are static, so a typo is a dev error, not a runtime condition.
     */
    EffectToken effectToken(String id);

    // ---- Combat ----

    /** Damages all worn armor by the given durability amount. */
    void damageArmor(ServerPlayer player, ServerLevel level, int amount);

    /** Reflects Thorns damage back at the attacker. */
    void reflectThorns(Player attacker, Mob mob, float reflected, ServerLevel level);

    /** Hurts a living entity from an explosion source. */
    void hurtFromExplosion(LivingEntity living, ServerLevel level, DamageSource source, float amount);

    /** Ignites the target for the given seconds. */
    void ignite(LivingEntity target, int seconds);

    /** Registers the HURT trigger against the version's damage event. */
    void registerHurtTrigger(MobHurtTrigger.HurtHandler handler);

    /**
     * Version-neutral TICK callback. Mirrors the per-second pass shape so
     * every adapter can forward its own server-tick event to it.
     */
    interface TickHandler {
        void onTick(MinecraftServer server);
    }

    /** Registers the TICK trigger against the version's server-tick event. */
    void registerTickTrigger(TickHandler handler);

    /**
     * Version-neutral DEATH callback. Mirrors the post-death shape so
     * every adapter can forward its own death event to it.
     */
    interface DeathHandler {
        void onDeath(LivingEntity entity, DamageSource source);
    }

    /** Registers the DEATH trigger against the version's death event. */
    void registerDeathTrigger(DeathHandler handler);

    // ---- Persisted rolls ----

    /** Stored roll for this UUID, or null if never rolled. */
    Rolled loadRoll(ServerLevel level, UUID uuid);

    /** Records the roll result for this UUID. */
    void storeRoll(ServerLevel level, UUID uuid, Rolled rolled);

    /** Removes stored state for this UUID. */
    void clearRoll(ServerLevel level, UUID uuid);
}
