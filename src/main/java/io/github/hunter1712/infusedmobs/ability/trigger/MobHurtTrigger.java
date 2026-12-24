package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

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

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(MobHurtTrigger::onAfterDamage);
    }

    static void onAfterDamage(
            LivingEntity entity, DamageSource source,
            float baseDamageTaken /* unused */, float damageTaken, boolean blocked
    ) {
        if (skipsDamage(blocked, source != null && source.is(DamageTypes.THORNS))) return;
        if (entity instanceof Mob mob) {
            onMobDamagedByPlayer(mob, source, damageTaken);
        } else if (entity instanceof Player player) {
            onPlayerDamagedByMob(player, source, damageTaken);
        }
    }

    /**
     * The two loop guards in front of every firing, on plain booleans: a
     * shield-blocked hit negates abilities, and reflection (Thorns-type)
     * damage never re-triggers them — deleting either re-opens the loop.
     */
    static boolean skipsDamage(boolean blocked, boolean thornsDamage) {
        return blocked || thornsDamage;
    }

    /** Player hit an Infused Mob — fire its Thorns Ability exactly once if present. */
    private static void onMobDamagedByPlayer(Mob mob, DamageSource source, float damageTaken) {
        Player player = findPlayerAttacker(source);
        if (player == null) return;
        InfusionGate.fireIfActive(mob, () -> AbilityRegistry.fireThorns(
                MobTierManager.getAbilitiesByTrigger(mob, TriggerType.HURT), mob, player, damageTaken));
    }

    /**
     * Resolves the player who dealt this damage, following projectile owners so a
     * Thorns mob reflects back at an archer just as an offensive mob poisons one.
     */
    private static Player findPlayerAttacker(DamageSource source) {
        return attackerOf(source, Player.class);
    }

    /**
     * Pure attack-classification truth table behind {@link #findPlayerAttacker}:
     * a direct player is an attack, otherwise only a player-owned projectile
     * is. On plain booleans for unit tests.
     */
    static boolean isPlayerAttack(boolean attackerIsPlayer, boolean attackerIsProjectile, boolean ownerIsPlayer) {
        return isAttack(attackerIsPlayer, attackerIsProjectile, ownerIsPlayer);
    }

    /** The shared truth table: a direct attacker of the kind, or a projectile owned by one. */
    private static boolean isAttack(boolean direct, boolean projectile, boolean ownerMatches) {
        return direct || (projectile && ownerMatches);
    }

    /** The attacker of the given kind: direct melee, else the projectile's owner. */
    private static <T extends Entity> T attackerOf(DamageSource source, Class<T> type) {
        Entity attacker = source.getEntity();
        Entity owner = attacker instanceof Projectile projectile ? projectile.getOwner() : null;
        if (!isAttack(type.isInstance(attacker), attacker instanceof Projectile, type.isInstance(owner))) {
            return null;
        }
        return type.isInstance(attacker) ? type.cast(attacker) : type.cast(owner);
    }

    /** Player damaged by an Infused Mob (melee or projectile) — fire its offensive HURT Abilities. */
    private static void onPlayerDamagedByMob(Player player, DamageSource source, float damageTaken) {
        Mob mob = findAttackingMob(source);
        if (mob == null) return;
        // Gate on the attacking mob's level and on abilities rather than tier
        // so Rupture split copies (which have no tier) still fire.
        InfusionGate.fireIfActive(mob, () -> AbilityRegistry.fireForTrigger(
                MobTierManager.getAbilitiesByTrigger(mob, TriggerType.HURT), TriggerType.HURT,
                mob, player, damageTaken));
    }

    /**
     * Resolves the attacking mob from a damage source, accounting for both
     * direct melee hits and projectile attacks (arrows, tridents, fireballs).
     */
    static Mob findAttackingMob(DamageSource source) {
        return attackerOf(source, Mob.class);
    }

    /**
     * Pure attack-classification truth table behind {@link #findAttackingMob}:
     * a direct mob is an attack, otherwise only a mob-owned projectile is.
     * Lives on plain booleans so unit tests pin the melee / mob-projectile /
     * non-mob / null matrix without Minecraft bootstrap; the caller only
     * extracts the three flags from the damage source.
     */
    static boolean isMobAttack(boolean attackerIsMob, boolean attackerIsProjectile, boolean ownerIsMob) {
        return isAttack(attackerIsMob, attackerIsProjectile, ownerIsMob);
    }
}
