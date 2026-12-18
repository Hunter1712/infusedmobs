package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Handles the {@link TriggerType#HURT} trigger for both melee and projectile
 * attacks involving Infused Mobs.
 * <p>
 * A single {@code AFTER_DAMAGE} handler covers both directions:
 * <ul>
 *   <li>player damaged by an Infused Mob → its offensive HURT Abilities fire,</li>
 *   <li>Infused Mob damaged by a player → its Thorns Ability reflects damage back.</li>
 * </ul>
 * Thorns is a HURT Ability whose effect does the reflection, so querying by
 * TriggerType tells the truth and passive iteration never visits it.
 * Reflection damage ({@link DamageTypes#THORNS}) never re-triggers either
 * path, which prevents infinite loops without any reentrancy state.
 * <p>
 * HURT fires against players only; mob-vs-mob hits never trigger Abilities.
 */
public final class MobHurtTrigger {

    private MobHurtTrigger() {}

    /**
     * Version-neutral HURT callback. Mirrors Fabric's post-damage shape so
     * every adapter can forward its own damage event to it.
     */
    public interface HurtHandler {
        void onHurt(LivingEntity entity, DamageSource source,
                    float baseDamageTaken, float damageTaken, boolean blocked);
    }

    public static void register() {
        Platform.hooks().registerHurtTrigger(MobHurtTrigger::onAfterDamage);
    }

    static void onAfterDamage(
            LivingEntity entity, DamageSource source,
            float baseDamageTaken /* unused */, float damageTaken, boolean blocked
    ) {
        if (blocked) return;            // Shield block negates abilities
        if (source.is(DamageTypes.THORNS)) return;  // Reflection damage — never re-trigger abilities
        // Fire-time gate: toggling the gamerule or world blacklist must stop
        // already-loaded mobs, not just future spawns. (After the blocked
        // return so the null-entity blocked path stays untouched.)
        if (!gateActive(entity)) return;

        if (entity instanceof Mob mob) {
            onMobDamagedByPlayer(mob, source, damageTaken);
        } else if (entity instanceof Player player) {
            onPlayerDamagedByMob(player, source, damageTaken);
        }
    }

    /** True when infusion is active in the entity's level (null/client = inactive). */
    private static boolean gateActive(LivingEntity entity) {
        return entity != null
                && entity.level() instanceof ServerLevel level
                && InfusionGate.status(level) == InfusionGate.Status.ACTIVE;
    }

    /** Player hit an Infused Mob — fire its Thorns Ability exactly once if present. */
    private static void onMobDamagedByPlayer(Mob mob, DamageSource source, float damageTaken) {
        Player player = findPlayerAttacker(source);
        if (player == null) return;
        AbilityRegistry.fireThorns(
                MobTierManager.getAbilitiesByTrigger(mob, TriggerType.HURT), mob, player, damageTaken);
    }

    /**
     * Resolves the player who dealt this damage, following projectile owners so a
     * Thorns mob reflects back at an archer just as an offensive mob poisons one.
     */
    private static Player findPlayerAttacker(DamageSource source) {
        Entity attacker = source.getEntity();
        Entity owner = attacker instanceof Projectile projectile ? projectile.getOwner() : null;
        if (!isPlayerAttack(attacker instanceof Player, attacker instanceof Projectile, owner instanceof Player)) {
            return null;
        }
        return attacker instanceof Player player ? player : (Player) owner;
    }

    /**
     * Pure attack-classification truth table behind {@link #findPlayerAttacker}:
     * a direct player is an attack, otherwise only a player-owned projectile
     * is. Twin of {@link #isMobAttack}, on plain booleans for unit tests.
     */
    static boolean isPlayerAttack(boolean attackerIsPlayer, boolean attackerIsProjectile, boolean ownerIsPlayer) {
        return attackerIsPlayer || (attackerIsProjectile && ownerIsPlayer);
    }

    /** Player damaged by an Infused Mob (melee or projectile) — fire its offensive HURT Abilities. */
    private static void onPlayerDamagedByMob(Player player, DamageSource source, float damageTaken) {
        Mob mob = findAttackingMob(source);
        if (mob == null) return;
        // Gate on abilities rather than tier so Rupture split copies
        // (which have no tier) still fire their HURT abilities.
        AbilityRegistry.fireForTrigger(
                MobTierManager.getAbilitiesByTrigger(mob, TriggerType.HURT), TriggerType.HURT,
                mob, player, damageTaken);
    }

    /**
     * Resolves the attacking mob from a damage source, accounting for both
     * direct melee hits and projectile attacks (arrows, tridents, fireballs).
     */
    static Mob findAttackingMob(DamageSource source) {
        Entity attacker = source.getEntity();
        Entity owner = attacker instanceof Projectile projectile ? projectile.getOwner() : null;
        if (!isMobAttack(attacker instanceof Mob, attacker instanceof Projectile, owner instanceof Mob)) {
            return null;
        }
        return attacker instanceof Mob mob ? mob : (Mob) owner;
    }

    /**
     * Pure attack-classification truth table behind {@link #findAttackingMob}:
     * a direct mob is an attack, otherwise only a mob-owned projectile is.
     * Lives on plain booleans so unit tests pin the melee / mob-projectile /
     * non-mob / null matrix without Minecraft bootstrap; the caller only
     * extracts the three flags from the damage source.
     */
    static boolean isMobAttack(boolean attackerIsMob, boolean attackerIsProjectile, boolean ownerIsMob) {
        return attackerIsMob || (attackerIsProjectile && ownerIsMob);
    }
}
