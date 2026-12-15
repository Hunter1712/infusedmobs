package io.github.hunter1712.infusedmobs.platform;

import io.github.hunter1712.infusedmobs.ability.EffectToken;
import io.github.hunter1712.infusedmobs.ability.trigger.MobHurtTrigger;
import io.github.hunter1712.infusedmobs.tier.Rolled;
import io.github.hunter1712.infusedmobs.tier.TierSavedData;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * Platform adapter for 26.x — modern identifier dimensions,
 * greedy-string world command input, Holder-based effects,
 * post-mitigation damage event and reasoned spawns.
 * <p>
 * Adapter size accepted: a single thin file per Versioned Source Set.
 * Duplication across versions is inherent — Mojang/Fabric APIs diverge
 * (Identifier versus ResourceLocation, Holder versus raw effects,
 * AFTER_DAMAGE versus ALLOW_DAMAGE, reasoned versus plain spawns,
 * hurtServer versus hurt, SavedDataType versus Factory/Function) — and no
 * further thinning is possible without a preprocessor.
 */
public final class VersionPlatform implements PlatformHooks {
    @Override
    public String dimensionId(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Entity> T spawn(EntityType<T> type, ServerLevel level, SpawnKind kind) {
        return (T) switch (kind) {
            case REINFORCEMENT -> type.create(level, EntitySpawnReason.REINFORCEMENT);
            case COMMAND -> type.create(level, EntitySpawnReason.COMMAND);
        };
    }

    @Override
    public void finalizeSpawn(Mob mob, ServerLevel level, SpawnKind kind) {
        EntitySpawnReason reason = switch (kind) {
            case REINFORCEMENT -> EntitySpawnReason.REINFORCEMENT;
            case COMMAND -> EntitySpawnReason.COMMAND;
        };
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), reason, null);
    }

    @Override
    public String entityKey(EntityType<?> type) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id == null ? null : id.toString();
    }

    @Override
    public EntityType<?> defaultEntity() {
        return BuiltInRegistries.ENTITY_TYPE.getValue(
                Identifier.fromNamespaceAndPath("minecraft", "zombie"));
    }

    @Override
    public Predicate<CommandSourceStack> gamemasterPermission() {
        return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> worldIdArgument(WorldIdArgument argument) {
        // Greedy phrase so namespace wildcards (e.g. `backrooms:*`) parse —
        // an Identifier argument would reject the star before the handler
        // ever runs. Ids contain no spaces, so a multi-word remainder
        // can only be a typo the handler rejects as an invalid id.
        return Commands.argument(argument.name(), StringArgument.greedyString());
    }

    @Override
    public String worldIdFromCommand(CommandContext<CommandSourceStack> ctx, WorldIdArgument argument) {
        String raw = StringArgument.getString(ctx, argument.name()).trim();
        // Expands the bare-name shorthand (`overworld`) the old
        // Identifier argument used to grant.
        if (raw.equals("*") || raw.contains(":")) return raw;
        return "minecraft:" + raw;
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> wordArgument(String name) {
        return Commands.argument(name, StringArgument.word());
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> greedyArgument(String name) {
        return Commands.argument(name, StringArgument.greedyString());
    }

    @Override
    public String stringValue(CommandContext<CommandSourceStack> ctx, String name) {
        return StringArgument.getString(ctx, name);
    }

    @Override
    public RequiredArgumentBuilder<CommandSourceStack, ?> entityArgument(String name, Object buildContext) {
        return Commands.argument(name, ResourceArgument.resource(Registries.ENTITY_TYPE));
    }

    @Override
    public SuggestionProvider<CommandSourceStack> suggestion(SuggestionHandler handler) {
        // 26.4 packs the tree for the client and only accepts serialisable
        // suggestions; AskServer hands generation back to the server.
        return new ServerOnlyCustomSuggestion() {
            @Override
            public CompletableFuture<Suggestions> generate(
                    MinecraftServer server, CommandContext<? extends SuggestionContext> ctx,
                    SuggestionsBuilder builder) {
                return handler.suggest(builder, server, (ServerLevel) ctx.getSource().level());
            }
        }.toBrigadier();
    }

    @Override
    public EffectToken effectToken(String id) {
        return switch (id) {
            case "slowness" -> new HolderToken(MobEffects.SLOWNESS);
            case "resistance" -> new HolderToken(MobEffects.RESISTANCE);
            case "strength" -> new HolderToken(MobEffects.STRENGTH);
            case "speed" -> new HolderToken(MobEffects.SPEED);
            case "poison" -> new HolderToken(MobEffects.POISON);
            case "wither" -> new HolderToken(MobEffects.WITHER);
            case "weakness" -> new HolderToken(MobEffects.WEAKNESS);
            case "regeneration" -> new HolderToken(MobEffects.REGENERATION);
            case null, default -> throw new IllegalArgumentException("Unknown effect id: '" + id + "'");
        };
    }

    @Override
    public void damageArmor(ServerPlayer player, ServerLevel level, int amount) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            player.getItemBySlot(slot).hurtAndBreak(amount, level, player, item -> {});
        }
    }

    @Override
    public void reflectThorns(Player attacker, Mob mob, float reflected, ServerLevel level) {
        attacker.hurtServer(level, attacker.damageSources().thorns(mob), reflected);
    }

    @Override
    public void hurtFromExplosion(LivingEntity living, ServerLevel level, DamageSource source, float amount) {
        living.hurtServer(level, source, amount);
    }

    @Override
    public void ignite(LivingEntity target, int seconds) {
        target.igniteForSeconds(seconds);
    }

    @Override
    public void registerHurtTrigger(MobHurtTrigger.HurtHandler handler) {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(handler::onHurt);
    }

    @Override
    public void registerTickTrigger(TickHandler handler) {
        ServerTickEvents.END_SERVER_TICK.register(handler::onTick);
    }

    @Override
    public void registerDeathTrigger(DeathHandler handler) {
        ServerLivingEntityEvents.AFTER_DEATH.register(handler::onDeath);
    }

    @Override
    public Rolled loadRoll(ServerLevel level, UUID uuid) {
        return TierSavedData.get(level).getRolled(uuid);
    }

    @Override
    public void storeRoll(ServerLevel level, UUID uuid, Rolled rolled) {
        TierSavedData.get(level).setRolled(uuid, rolled);
    }

    @Override
    public void clearRoll(ServerLevel level, UUID uuid) {
        TierSavedData.get(level).remove(uuid);
    }

    /**
     * Typed token carrying a modern holder effect — no casts at the boundary.
     */
    private record HolderToken(Holder<MobEffect> effect) implements EffectToken {
        @Override
        public void applyHurt(LivingEntity target, int duration, int amplifier) {
            target.addEffect(new MobEffectInstance(effect, duration, amplifier));
        }

        @Override
        public void applyTick(LivingEntity mob, int duration, int amplifier) {
            mob.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false, false));
        }
    }
}
