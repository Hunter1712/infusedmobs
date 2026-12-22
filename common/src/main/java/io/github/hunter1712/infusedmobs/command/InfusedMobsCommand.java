package io.github.hunter1712.infusedmobs.command;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.config.NametagMode;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.platform.PlatformHooks;
import io.github.hunter1712.infusedmobs.platform.WorldIdArgument;
import io.github.hunter1712.infusedmobs.placement.SafePlacement;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTier;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;
import io.github.hunter1712.infusedmobs.tier.NametagPresentation;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Registers and handles the {@code /infusedmobs} command tree.
 * <p>
 * All subcommands require gamemaster-level permissions.
 */
public final class InfusedMobsCommand {

    /** The one world-id argument, passed to both registration and extraction. */
    private static final WorldIdArgument WORLD_ARG = new WorldIdArgument("world");

    private InfusedMobsCommand() {}

    // ========================================
    // Registration
    // ========================================

    /** Binds the command to the Fabric event bus. Call once during mod init. */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                register(dispatcher, buildContext));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, Object buildContext) {
        dispatcher.register(Commands.literal("infusedmobs")
                .requires(Platform.hooks().gamemasterPermission())
                .executes(InfusedMobsCommand::executeHelp)

                // --- help ---
                .then(Commands.literal("help")
                        .executes(InfusedMobsCommand::executeHelp))

                // --- nametag ---
                .then(Commands.literal("nametag")
                        .then(Commands.literal("on")
                                .executes(ctx -> setNametags(ctx, NametagMode.ON)))
                        .then(Commands.literal("off")
                                .executes(ctx -> setNametags(ctx, NametagMode.OFF)))
                        .then(Commands.literal("hover")
                                .executes(ctx -> setNametags(ctx, NametagMode.HOVER)))
                        .executes(InfusedMobsCommand::showNametagStatus))

                // --- world ---
                .then(Commands.literal("world")
                        .then(Commands.literal("add")
                                .then(Platform.hooks().worldIdArgument(WORLD_ARG)
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestWorldIds))
                                        .executes(InfusedMobsCommand::worldAdd)))
                        .then(Commands.literal("remove")
                                .then(Platform.hooks().worldIdArgument(WORLD_ARG)
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestWorldIds))
                                        .executes(InfusedMobsCommand::worldRemove)))
                        .then(Commands.literal("list")
                                .executes(InfusedMobsCommand::worldList))
                        .executes(InfusedMobsCommand::worldList))

                // --- mob ---
                .then(Commands.literal("mob")
                        .then(Commands.literal("add")
                                .then(Platform.hooks().entityArgument("entity", buildContext)
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestHostileEntities))
                                        .executes(ctx -> mobAdd(ctx,
                                                Platform.hooks().entityTypeFromCommand(ctx, "entity")))))
                        .then(Commands.literal("remove")
                                .then(Platform.hooks().entityArgument("entity", buildContext)
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestHostileEntities))
                                        .executes(ctx -> mobRemove(ctx,
                                                Platform.hooks().entityTypeFromCommand(ctx, "entity")))))
                        .then(Commands.literal("list")
                                .executes(InfusedMobsCommand::mobList))
                        .executes(InfusedMobsCommand::mobList))

                // --- ability ---
                .then(Commands.literal("ability")
                        .then(Commands.literal("disable")
                                .then(Platform.hooks().wordArgument("id")
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestAbilityIds))
                                        .executes(ctx -> mutateAbilityBlacklist(ctx, true))))
                        .then(Commands.literal("enable")
                                .then(Platform.hooks().wordArgument("id")
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestAbilityIds))
                                        .executes(ctx -> mutateAbilityBlacklist(ctx, false))))
                        .then(Commands.literal("list")
                                .executes(InfusedMobsCommand::abilityList))
                        .executes(InfusedMobsCommand::abilityList))

                // --- reload ---
                .then(Commands.literal("reload")
                        .executes(InfusedMobsCommand::executeReload))

                // --- list ---
                .then(Commands.literal("list")
                        .executes(InfusedMobsCommand::executeList))

                // --- summon ---
                .then(Commands.literal("summon")
                        .then(Platform.hooks().wordArgument("tier")
                                .suggests(Platform.hooks().suggestion((builder, server, level) -> {
                                    for (MobTier tier : MobTier.values()) {
                                        builder.suggest(tier.name().toLowerCase());
                                    }
                                    return builder.buildFuture();
                                }))
                                .executes(ctx -> summon(ctx,
                                        Platform.hooks().stringValue(ctx, "tier"),
                                        null, null)) // default zombie
                                .then(Platform.hooks().entityArgument("entity", buildContext)
                                        .suggests(Platform.hooks().suggestion(InfusedMobsCommand::suggestHostileEntities))
                                        .executes(ctx -> summon(ctx,
                                                Platform.hooks().stringValue(ctx, "tier"),
                                                Platform.hooks().entityTypeFromCommand(ctx, "entity"),
                                                null))
                                        .then(Platform.hooks().greedyArgument("abilities")
                                                 .suggests(Platform.hooks().suggestion(AbilitySuggestions::suggest))
                                                 .executes(ctx -> {
                                                     AbilityParser.Parsed parsed = AbilityParser.parse(
                                                             Platform.hooks().stringValue(ctx, "abilities"));
                                                     if (!parsed.unknown().isEmpty()) {
                                                         sendUnknownAbilities(ctx, parsed.unknown());
                                                         return 0;
                                                     }
                                                     return summon(ctx,
                                                             Platform.hooks().stringValue(ctx, "tier"),
                                                             Platform.hooks().entityTypeFromCommand(ctx, "entity"),
                                                             parsed.abilities());
                                                  })))))
        );
    }

    // ========================================
    // Command handlers
    // ========================================

    /** Shows available commands. */
    private static int executeHelp(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        source.sendSystemMessage(Component.literal(
                "§e--- InfusedMobs Commands ---"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs §7— show this help"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs nametag [on|off|hover] §7— show or set nametag mode"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs world add|remove <world> §7— blacklist a world (disables the mod there)"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs world list §7— show blacklisted worlds"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs mob add|remove <entity> §7— blacklist a mob type (stays vanilla)"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs mob list §7— show blacklisted mob types"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs ability disable|enable <id> §7— stop/restore an ability for future rolls"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs ability list §7— show enabled and disabled abilities"));
        source.sendSystemMessage(Component.literal(
                "§f/gamerule infusedmobs:enabled [true|false] §7— enable/disable the mod in this world"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs reload §7— reload config from disk"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs list §7— list all hostile mob types that can be infused"));
        source.sendSystemMessage(Component.literal(
                "§f/infusedmobs summon <tier> [entity] [abilities] §7— spawn an Infused Mob at crosshair (abilities require an entity)"));
        source.sendSystemMessage(Component.literal(
                "§8Tiers: " + tierOptions() + " §8| Abilities: space-separated IDs (e.g., bane thorns)"));
        return 1;
    }

    // ========================================
    // /infusedmobs nametag [on|off|hover]
    // ========================================

    private static String modeColour(NametagMode mode) {
        return switch (mode) {
            case ON -> "§a";
            case OFF -> "§c";
            case HOVER -> "§b";
        };
    }

    /** Reports the current nametag mode. */
    private static int showNametagStatus(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        NametagMode mode = ModConfig.get().effectiveNametagMode();
        source.sendSuccess(() -> Component.literal(
                "§eNametag mode is currently §f" + modeColour(mode)
                        + mode.id().toUpperCase(Locale.ROOT)), false);
        return 1;
    }

    /** Sets the nametag mode and refreshes all loaded Infused Mobs. */
    private static int setNametags(CommandContext<CommandSourceStack> ctx, NametagMode mode) {
        CommandSourceStack source = ctx.getSource();
        ModConfig.Instance updated = ModConfig.get().withNametagMode(mode);
        ModConfig.ConfigOutcome outcome = ModConfig.swapInstance(updated);
        NametagPresentation.refresh(source.getServer(), mode);
        return report(source, outcome, "§eNametag mode set to §f" + modeColour(mode)
                + mode.id().toUpperCase(Locale.ROOT));
    }

    /** One reporting seam for every config lifecycle action. */
    private static int report(CommandSourceStack source, ModConfig.ConfigOutcome outcome, String successMessage) {
        return sendReply(source, outcome.success(),
                outcome.success() ? successMessage : outcome.message(), true);
    }

    /** The one send path behind every config-mutating reply. */
    private static int sendReply(CommandSourceStack source, boolean success,
                                 String message, boolean broadcast) {
        if (success) source.sendSuccess(() -> Component.literal(message), broadcast);
        else source.sendFailure(Component.literal(message));
        return success ? 1 : 0;
    }

    // ========================================
    // /infusedmobs world add|remove <world> | list
    // ========================================

    /** Adds a world to the blacklist and persists. */
    private static int worldAdd(CommandContext<CommandSourceStack> ctx) {
        return mutateWorldBlacklist(ctx, true);
    }

    /** Removes a world from the blacklist and persists. */
    private static int worldRemove(CommandContext<CommandSourceStack> ctx) {
        return mutateWorldBlacklist(ctx, false);
    }

    /** Shared add/remove behind {@code world add|remove}: edits, persists, and reports. */
    private static int mutateWorldBlacklist(CommandContext<CommandSourceStack> ctx, boolean add) {
        CommandSourceStack source = ctx.getSource();
        String worldId = Platform.hooks().worldIdFromCommand(ctx, WORLD_ARG);
        if (!ModConfig.Instance.isValidBlacklistEntry(worldId)) {
            source.sendFailure(Component.literal(
                    "§cInvalid world id '" + worldId + "'. Use namespace:path, namespace:* or *."));
            return 0;
        }

        ModConfig.Instance current = ModConfig.get();
        BlacklistEdit.Result edited = BlacklistEdit.edit(current.worldBlacklist(), worldId, add);
        String message = add
                ? "§eAdded §f" + worldId + " §eto the blacklist. The mod is now disabled there."
                : "§eRemoved §f" + worldId + " §efrom the blacklist. The mod is now active there.";
        int result = reportBlacklistEdit(source, "World", worldId, edited, message, current::withWorldBlacklist);
        // Ungating restores names in that dimension, same as the gamerule-on refresh.
        if (!add && edited.outcome() == BlacklistEdit.Outcome.REMOVED) {
            NametagPresentation.refresh(source.getServer(), ModConfig.get().effectiveNametagMode());
        }
        return result;
    }

    /**
     * The reply after persisting a changed edit: the caller's success text on
     * a good write, the outcome's own wording on failure. Pure, so a test can
     * drive it with any {@link ModConfig.ConfigOutcome}.
     */
    static BlacklistEdit.Reply persistedReply(ModConfig.ConfigOutcome outcome, String successMessage) {
        return outcome.success()
                ? new BlacklistEdit.Reply(successMessage, true)
                : new BlacklistEdit.Reply(outcome.message(), false);
    }

    /**
     * One edit-and-report seam for the world, mob and Ability blacklist
     * handlers: a no-op stops at the pure reply, a changed list is persisted
     * through the same config lifecycle as every other config mutation.
     */
    private static int reportBlacklistEdit(
            CommandSourceStack source, String label, String id, BlacklistEdit.Result edited,
            String successMessage, java.util.function.Function<List<String>, ModConfig.Instance> withList) {
        Optional<BlacklistEdit.Reply> terminal = BlacklistEdit.noChangeReply(edited.outcome(), label, id);
        if (terminal.isPresent()) {
            BlacklistEdit.Reply reply = terminal.get();
            return sendReply(source, reply.success(), reply.message(), false);
        }
        BlacklistEdit.Reply reply = persistedReply(
                ModConfig.swapInstance(withList.apply(edited.updated())), successMessage);
        return sendReply(source, reply.success(), reply.message(), true);
    }

    /** Lists all worlds currently on the blacklist. */
    private static int worldList(CommandContext<CommandSourceStack> ctx) {
        return listBlacklist(ctx.getSource(), ModConfig.get().worldBlacklist(), "world",
                "The world blacklist is empty — the mod is active in all worlds.",
                "World blacklist");
    }

    // ========================================
    // /infusedmobs mob add|remove <entity> | list
    // ========================================

    /** Adds a mob type to the blacklist and persists. */
    private static int mobAdd(CommandContext<CommandSourceStack> ctx, EntityType<?> entityType) {
        return mutateMobBlacklist(ctx.getSource(), entityType, true);
    }

    /** Removes a mob type from the blacklist and persists. */
    private static int mobRemove(CommandContext<CommandSourceStack> ctx, EntityType<?> entityType) {
        return mutateMobBlacklist(ctx.getSource(), entityType, false);
    }

    /** Shared add/remove behind {@code mob add|remove}: edits, persists, and reports. */
    private static int mutateMobBlacklist(CommandSourceStack source, EntityType<?> entityType, boolean add) {
        String entityId = Platform.hooks().entityKey(entityType);
        if (entityId == null) {
            source.sendFailure(Component.literal("§cThat entity type is not registered."));
            return 0;
        }
        // Adding a non-monster type would persist a forever-inert entry:
        // natural infusion never evaluates non-MONSTER categories. Removal
        // stays allowed so inert entries already on disk can be cleared.
        if (add && !isNaturalMonster(entityType.getCategory())) {
            source.sendFailure(Component.literal(
                    "§c" + entityId + " is not a monster type — only monster types can be added to the Mob Blacklist."));
            return 0;
        }

        ModConfig.Instance current = ModConfig.get();
        BlacklistEdit.Result edited = BlacklistEdit.edit(current.mobBlacklist(), entityId, add);
        String message = add
                ? "§eAdded §f" + entityId + " §eto the blacklist. It now always spawns vanilla."
                : "§eRemoved §f" + entityId + " §efrom the blacklist. It can now infuse naturally.";
        return reportBlacklistEdit(source, "Mob", entityId, edited, message, current::withMobBlacklist);
    }

    /** Lists all mob types currently on the blacklist. */
    private static int mobList(CommandContext<CommandSourceStack> ctx) {
        return listBlacklist(ctx.getSource(), ModConfig.get().mobBlacklist(), "mob",
                "The mob blacklist is empty — every hostile mob can infuse.",
                "Mob blacklist");
    }

    private static int listBlacklist(CommandSourceStack source, List<String> blacklist,
                                     String kind, String emptyMessage, String title) {
        if (blacklist.isEmpty()) {
            source.sendSuccess(() -> Component.literal("§e" + emptyMessage), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal(
                "§e" + title + " (" + blacklist.size() + "):"), false);
        for (String entry : blacklist) {
            source.sendSystemMessage(Component.literal("§f - " + entry));
        }
        return 1;
    }

    // ========================================
    // /infusedmobs ability disable|enable <id> | list
    // ========================================

    /** Shared add/remove behind {@code ability disable|enable}: edits, persists, and reports. */
    private static int mutateAbilityBlacklist(CommandContext<CommandSourceStack> ctx, boolean disable) {
        CommandSourceStack source = ctx.getSource();
        String id = Platform.hooks().stringValue(ctx, "id").toLowerCase(Locale.ROOT);
        if (AbilityRegistry.getById(id) == null) {
            sendUnknownAbilities(ctx, List.of(id));
            return 0;
        }

        ModConfig.Instance current = ModConfig.get();
        BlacklistEdit.Result edited = BlacklistEdit.edit(current.disabledAbilities(), id, disable);
        String message = disable
                ? "§eDisabled §f" + id + " §e— future rolls no longer draw it. Existing mobs keep it."
                : "§eEnabled §f" + id + " §e— future rolls can draw it again.";
        return reportBlacklistEdit(source, "Ability", id, edited, message, current::withDisabledAbilities);
    }

    /** Lists every Ability with its enabled/disabled state. */
    private static int abilityList(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<String> ids = AbilityRegistry.getAllAbilityIds();
        ModConfig.Instance config = ModConfig.get();
        source.sendSuccess(() -> Component.literal(
                "§eAbilities (" + ids.size() + ") — §agreen = enabled§e, §cred = disabled§e:"), false);
        for (String id : ids) {
            boolean disabled = config.isAbilityDisabled(id);
            source.sendSystemMessage(Component.literal(
                    (disabled ? "§c - " : "§a - ") + id + (disabled ? " §7(disabled)" : "")));
        }
        return 1;
    }

    /** Tab-completion provider suggesting every registered Ability id. */
    private static CompletableFuture<Suggestions> suggestAbilityIds(
            SuggestionsBuilder builder, MinecraftServer server, ServerLevel level) {
        for (String id : AbilityRegistry.getAllAbilityIds()) {
            builder.suggest(id);
        }
        return builder.buildFuture();
    }

    /** Tab-completion provider suggesting hostile (infusable) entity ids. */
    private static CompletableFuture<Suggestions> suggestHostileEntities(
            SuggestionsBuilder builder, MinecraftServer server, ServerLevel level) {
        for (String key : infusableKeys()) {
            builder.suggest(key);
        }
        return builder.buildFuture();
    }

    /** Tab-completion provider suggesting loaded world dimension ids + the current world. */
    private static CompletableFuture<Suggestions> suggestWorldIds(
            SuggestionsBuilder builder, MinecraftServer server, ServerLevel level) {
        // Always suggest the world the caller is standing in first.
        String currentWorld = Platform.hooks().dimensionId(level);
        builder.suggest(currentWorld);

        // Then suggest every other loaded level's dimension id.
        for (ServerLevel other : server.getAllLevels()) {
            String id = Platform.hooks().dimensionId(other);
            if (!id.equals(currentWorld)) {
                builder.suggest(id);
            }
        }
        return builder.buildFuture();
    }

    // ========================================
    // /infusedmobs reload
    // ========================================

    /** Reloads config from disk and refreshes nametags. */
    private static int executeReload(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ModConfig.ConfigOutcome outcome = ModConfig.load(AbilityRegistry.getAllAbilityIds());
        NametagPresentation.refresh(source.getServer(), ModConfig.get().effectiveNametagMode());
        return report(source, outcome, outcome.message());
    }

    // ========================================
    // /infusedmobs summon <tier> [entity] [abilities]
    // ========================================

    /**
     * Spawns an Infused Mob at the command source's crosshair/position,
     * optionally with specific abilities (or random if null/empty).
     * Natural infusion targets hostile mobs only; summon accepts any mob
     * so players can test tiers on demand. Abilities require an entity
     * argument — {@code summon <tier> <abilities>} without an entity is
     * not supported by the command tree.
     */
    private static int summon(CommandContext<CommandSourceStack> ctx, String tierName,
                              EntityType<?> entityType, List<Ability> abilities) {
        CommandSourceStack source = ctx.getSource();

        // Parse tier case-insensitively; null means unknown.
        MobTier tier = MobTier.parse(tierName);
        if (tier == null) {
            source.sendFailure(Component.literal(
                    "§cUnknown tier: " + tierName + ". Use: " + tierOptions() + "."));
            return 0;
        }

        // If entity is null (convenience overload), default to zombie
        if (entityType == null) {
            entityType = Platform.hooks().defaultEntity();
            if (entityType == null) {
                source.sendFailure(Component.literal("§cDefault entity (zombie) is missing from the registry."));
                return 0;
            }
        }

        Vec3 spawnPos;
        if (source.getEntity() instanceof ServerPlayer player) {
            HitResult hit = player.pick(ModConfig.get().summonRangeBlocks(), 1.0F, false);
            spawnPos = hit instanceof BlockHitResult blockHit ? blockHit.getLocation() : source.getPosition();
        } else {
            spawnPos = source.getPosition();
        }
        ServerLevel level = source.getLevel();

        // One gate decision for summon: the gate module owns both the status
        // and its refusal wording, so blacklist and gamerule cannot drift.
        var refusal = InfusionGate.refusalMessage(
                InfusionGate.status(level), Platform.hooks().dimensionId(level));
        if (refusal.isPresent()) {
            source.sendFailure(Component.literal(refusal.get()));
            return 0;
        }

        // One spawn-and-register sequence (see MobTierManager.attemptSpawn):
        // spawn -> place -> finalize -> assign -> add, cleanup on failed add.
        Mob[] summoned = new Mob[1];
        EntityType<?> summonType = entityType;
        MobTierManager.SpawnOutcome outcome = MobTierManager.attemptSpawn(
                () -> {
                    Entity raw = Platform.hooks().spawn(summonType, level, PlatformHooks.SpawnKind.COMMAND);
                    if (raw instanceof Mob mob) {
                        summoned[0] = mob;
                        return mob;
                    }
                    return null;
                },
                mob -> SafePlacement.findHereOrNearby(level, mob, spawnPos, false, Set.of()).isPresent(),
                // Vanilla /summon finalises the spawn; mobs such as Warden seed their
                // brain state there, so skipping this makes them dig immediately.
                mob -> Platform.hooks().finalizeSpawn(mob, level, PlatformHooks.SpawnKind.COMMAND),
                // Use specific abilities if provided, otherwise draw random ones per tier config
                // (Cinder random draws exclude Bequest — explicit ids still allow it as operator intent)
                mob -> MobTierManager.assignSpecificTier(mob, tier,
                        (abilities != null && !abilities.isEmpty())
                                ? abilities
                                : MobTierManager.drawTierAbilities(tier,
                                        ModConfig.get().forTier(tier).abilityCount(), ModConfig.get())),
                mob -> level.addFreshEntity(mob),
                MobTierManager::removeMob);
        if (outcome == MobTierManager.SpawnOutcome.NO_SPAWN) {
            source.sendFailure(Component.literal(
                    "§c" + entityType.getDescription().getString() + " is not a mob."));
            return 0;
        }
        if (outcome == MobTierManager.SpawnOutcome.PLACE_FAILED) {
            source.sendFailure(Component.literal("§cNo free space at or near that position."));
            return 0;
        }
        if (outcome == MobTierManager.SpawnOutcome.ADD_FAILED) {
            source.sendFailure(Component.literal("§cFailed to spawn entity."));
            return 0;
        }
        Vec3 placedPos = summoned[0].position();

        String entityName = entityType.getDescription().getString();
        String pos = String.format("§7[%.1f, %.1f, %.1f]§r",
                placedPos.x, placedPos.y, placedPos.z);
        boolean adjusted = !placedPos.equals(spawnPos);
        source.sendSuccess(() -> Component.literal(
                "§aSpawned §f" + tier.colourCode() + tier.name()
                        + " §f" + entityName + " §aat " + pos + "."
                        + (adjusted ? " §7(adjusted to a free spot)" : "")), true);
        return 1;
    }

    /**
     * Reports unknown ability IDs with closest-match hints. */
    private static void sendUnknownAbilities(CommandContext<CommandSourceStack> ctx, List<String> unknown) {
        ctx.getSource().sendFailure(Component.literal(
                AbilitySuggestions.formatUnknown(unknown, AbilityRegistry.getAllAbilityIds())));
    }

    // ========================================
    // /infusedmobs list
    // ========================================

    /** Lists all hostile mob types that can be infused naturally with tiers. */
    private static int executeList(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<String> keys = naturalKeys();
        StringBuilder sb = new StringBuilder("§e--- Hostile Mobs ---\n§7");
        sb.append(String.join("§7, ", keys));
        source.sendSystemMessage(Component.literal(sb.toString()));
        source.sendSystemMessage(Component.literal(
                "§8" + keys.size() + " hostile mob type(s) can be infused naturally"));
        return 1;
    }

    // ========================================
    // Helpers
    // ========================================

    /** Natural infusion eligibility: monster category, regardless of summonability. */
    static boolean isNaturalMonster(MobCategory category) {
        return category == MobCategory.MONSTER;
    }

    /** Summonable MONSTER — used by command arguments and suggestions. */
    static boolean isSummonableMonster(MobCategory category, boolean canSummon) {
        return canSummon && isNaturalMonster(category);
    }

    /** Tier options derived from the enum so summon errors and help text never rot when a Tier is added. */
    private static String tierOptions() {
        return String.join(", ",
                Arrays.stream(MobTier.values())
                        .map(t -> t.name().toLowerCase(Locale.ROOT))
                        .toList());
    }

    private static List<String> keysFor(java.util.function.Predicate<EntityType<?>> predicate) {
        List<String> keys = new java.util.ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (predicate.test(type)) {
                String key = Platform.hooks().entityKey(type);
                if (key != null) keys.add(key);
            }
        }
        return keys;
    }

    private static List<String> infusableKeys() {
        return keysFor(type -> isSummonableMonster(type.getCategory(), type.canSummon()));
    }

    private static List<String> naturalKeys() {
        return keysFor(type -> isNaturalMonster(type.getCategory()));
    }

}
