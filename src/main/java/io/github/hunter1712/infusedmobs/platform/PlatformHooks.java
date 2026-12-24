package io.github.hunter1712.infusedmobs.platform;

import io.github.hunter1712.infusedmobs.ability.EffectToken;
import io.github.hunter1712.infusedmobs.tier.Rolled;
import io.github.hunter1712.infusedmobs.tier.TierSavedData;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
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
     * <p>
     * Shared default: the string read itself is version-owned
     * ({@link #stringValue}), the bare-name expansion is not — adapters
     * inherit this body instead of copying it.
     */
    default String worldIdFromCommand(CommandContext<CommandSourceStack> ctx, WorldIdArgument argument) {
        return expandWorldId(stringValue(ctx, argument.name()));
    }

    /**
     * Bare-name expansion behind {@link #worldIdFromCommand}: trims, keeps
     * the global wildcard and namespaced ids (incl. {@code namespace:*})
     * untouched, and grants bare names the {@code minecraft:} namespace the
     * old identifier argument used to. Pure, so tests pin it directly.
     */
    static String expandWorldId(String raw) {
        String trimmed = raw.trim();
        if (trimmed.equals("*") || trimmed.contains(":")) return trimmed;
        return "minecraft:" + trimmed;
    }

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
     * Extracts the entity type value from a command context — the reading
     * half of {@link #entityArgument}, behind the same seam (ADR-0008).
     * Shared default while the extraction call is version-stable; an
     * adapter overrides it the version its shape moves.
     */
    default EntityType<?> entityTypeFromCommand(CommandContext<CommandSourceStack> ctx, String name)
            throws CommandSyntaxException {
        return ResourceArgument.getSummonableEntityType(ctx, name).value();
    }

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
     * <p>
     * Shared default: adapters supply only the constant mapping via
     * {@link #effectHolder}; the token wrapping lives here once.
     */
    default EffectToken effectToken(String id) {
        return new HolderToken(effectHolder(id));
    }

    /**
     * The version's holder for a known effect id (see {@link #effectToken}).
     * Only the constant names diverge per version; adapters fail fast on
     * unknown ids exactly like {@code effectToken} documents.
     */
    Holder<MobEffect> effectHolder(String id);

    // ---- Combat ----

    /**
     * Damages one randomly chosen worn armour piece by the given durability
     * amount (Vitriol's rule; any future caller inherits it). Shared default:
     * the worn-piece check and loop are version-invariant, adapters inherit.
     */
    default void damageArmor(ServerPlayer player, ServerLevel level, int amount) {
        List<EquipmentSlot> worn = new ArrayList<>();
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            if (!player.getItemBySlot(slot).isEmpty()) worn.add(slot);
        }
        if (!worn.isEmpty()) {
            EquipmentSlot piece = worn.get(ThreadLocalRandom.current().nextInt(worn.size()));
            player.getItemBySlot(piece).hurtAndBreak(amount, level, player, item -> {});
        }
    }

    /**
     * Hurts a living entity from the given source. The one genuinely
     * divergent line behind thorns and explosions: modern versions hurt
     * through {@code hurtServer(level, ...)}, 1.21.1 through
     * {@code hurt(...)} — adapters implement only this.
     */
    void hurtEntity(LivingEntity living, ServerLevel level, DamageSource source, float amount);

    /**
     * True when no solid block stands between the two points: death
     * effects reach by blast and inheritance, not through walls. The ray
     * is block-only (fluids never shield), from eye to eye. Shared
     * default; the clip call is version-stable.
     */
    default boolean lineOfSight(ServerLevel level, Vec3 from, Vec3 to, Entity ignored) {
        var hit = level.clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ignored));
        return !obstructed(hit, from, to);
    }

    /** Pure wall decision behind {@link #lineOfSight}: a block hit strictly before the target obstructs. */
    static boolean obstructed(HitResult hit, Vec3 from, Vec3 to) {
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        return hit.getLocation().distanceTo(from) < from.distanceTo(to) - 1e-4;
    }

    // ---- Persisted rolls ----

    /**
     * The adapter's persistent roll attachment type. The roll lives in the
     * mob's own saved data — the same file as its boosted health bases — so
     * a crash can never keep one and lose the other.
     */
    AttachmentType<Rolled> rolledType();

    /**
     * Stored roll for this mob, or null if never rolled. Shared default:
     * the attached roll wins; a legacy central entry (pre-move saves in
     * {@link TierSavedData}) is adopted onto the mob on first read. The
     * central copy is deliberately NOT deleted here: the two files save at
     * different times, so deleting it in the same step as the attach would
     * let a crash between the saves lose the roll while the boosted health
     * base (chunk data) survives — the mob would then re-roll and stack its
     * boost. The legacy copy is removed by {@link #clearRoll} on
     * death/despawn/dimension change instead.
     */
    default Rolled loadRoll(Mob mob) {
        Rolled attached = mob.getAttached(rolledType());
        if (attached != null) return attached;
        if (!(mob.level() instanceof ServerLevel level)) return null;
        Rolled legacy = TierSavedData.get(level).getRolled(mob.getUUID());
        if (legacy != null) {
            mob.setAttached(rolledType(), legacy);
        }
        return legacy;
    }

    /** Records the roll on the mob itself. Shared default, see {@link #loadRoll}. */
    default void storeRoll(Mob mob, Rolled rolled) {
        mob.setAttached(rolledType(), rolled);
    }

    /** Removes the roll from the mob and any legacy central entry. Shared default, see {@link #loadRoll}. */
    default void clearRoll(Mob mob) {
        mob.removeAttached(rolledType());
        if (mob.level() instanceof ServerLevel level) {
            TierSavedData.get(level).remove(mob.getUUID());
        }
    }

    /** Removes only the legacy central entry in the given level (dimension-change cleanup). */
    default void clearLegacyRoll(ServerLevel level, UUID uuid) {
        TierSavedData.get(level).remove(uuid);
    }

    // ---- Plain verdict stamp (entity saved data) ----

    /**
     * Called once during mod init so adapters can register persistent entity
     * data types before any entity data is read.
     */
    default void registerAttachments() {}

    /**
     * The adapter's persistent plain-stamp attachment type. Shared defaults
     * below own the read/write/clear boilerplate; only the type creation
     * (identifier class differs per version) stays in each adapter.
     */
    AttachmentType<Boolean> plainStampType();

    /** True when the mob carries the invisible plain stamp in its entity data. */
    default boolean hasPlainStamp(Mob mob) {
        return Boolean.TRUE.equals(mob.getAttachedOrElse(plainStampType(), Boolean.FALSE));
    }

    /** Writes the invisible plain stamp into the mob's entity saved data. */
    default void markPlain(Mob mob) {
        mob.setAttached(plainStampType(), Boolean.TRUE);
    }

    /** Clears the plain stamp when a powered assignment converts the mob. */
    default void clearPlainStamp(Mob mob) {
        mob.removeAttached(plainStampType());
    }
}
