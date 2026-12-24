package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Handles the {@link TriggerType#DEATH} trigger.
 * <p>
 * Fires all DEATH abilities in the fixed priority order (Combust, then
 * Rupture, then Bequest) so copies and converts spawn after the parent's
 * blast, then cleans up tier tracking to prevent memory leaks. Gating,
 * queueing of domino deaths, and cleanup-always semantics are the
 * Gamerule Gate protocol's ({@link InfusionGate#dispatchDeath}): effects
 * assume permission to act instead of re-checking it.
 */
public final class MobDeathTrigger {

    private MobDeathTrigger() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(MobDeathTrigger::onDeath);
    }

    static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof Mob mob)) return;

        LivingEntity killer = resolveKiller(source.getEntity());
        InfusionGate.dispatchDeath(mob,
                // Fire ALL DEATH abilities
                () -> AbilityRegistry.fireForTrigger(
                        MobTierManager.getAbilitiesByTrigger(mob, TriggerType.DEATH), TriggerType.DEATH,
                        mob, killer, 0f),
                // Clean up tracking — runs even when gated off
                () -> MobTierManager.removeMob(mob));
    }

    /**
     * Pure killer resolution behind {@link #onDeath}: the damage-source
     * owner passes through only when living, else null. Plain reference
     * logic so tests pin the mapping without a damage source.
     */
    static LivingEntity resolveKiller(Entity attacker) {
        return attacker instanceof LivingEntity living ? living : null;
    }
}
