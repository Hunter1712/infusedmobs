package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.test.FakePlatform;
import io.github.hunter1712.infusedmobs.test.IsolatedState;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the HURT trigger's attacker-resolution truth table: direct melee and
 * mob-owned projectiles count as Infused Mob attacks; anything else does
 * not. Runs on the pure boolean seam — no entities, no bootstrap.
 */
@ExtendWith(IsolatedState.class)
class MobHurtTriggerTest {

    @Test
    void directMeleeCounts() {
        assertTrue(MobHurtTrigger.isMobAttack(true, false, false));
    }

    @Test
    void mobOwnedProjectileCounts() {
        assertTrue(MobHurtTrigger.isMobAttack(false, true, true));
    }

    @Test
    void nonMobOwnerDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, true, false));
    }

    @Test
    void nullAttackerDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, false, false));
    }

    @Test
    void nonMobNonProjectileDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, false, true));
    }

    // ---- isPlayerAttack — the Thorns-side twin of the table above ----

    @Test
    void directPlayerMeleeCountsForThorns() {
        assertTrue(MobHurtTrigger.isPlayerAttack(true, false, false));
    }

    @Test
    void playerOwnedProjectileCountsForThorns() {
        assertTrue(MobHurtTrigger.isPlayerAttack(false, true, true));
    }

    @Test
    void mobOwnedProjectileDoesNotCountForThorns() {
        assertFalse(MobHurtTrigger.isPlayerAttack(false, true, false));
    }

    @Test
    void nullAttackerDoesNotCountForThorns() {
        assertFalse(MobHurtTrigger.isPlayerAttack(false, false, false));
    }

    // ---- skipsDamage — the loop guards in front of every HURT firing ----

    @Test
    void blockedHitIsSkipped() {
        assertTrue(MobHurtTrigger.skipsDamage(true, false));
    }

    @Test
    void thornsDamageIsSkipped() {
        assertTrue(MobHurtTrigger.skipsDamage(false, true));
    }

    @Test
    void ordinaryHitIsNotSkipped() {
        assertFalse(MobHurtTrigger.skipsDamage(false, false));
    }

    @Test
    void blockedHitFiresNothingThroughTheHandler() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        MobHurtTrigger.onAfterDamage(null, null, 0f, 0f, true);

        assertEquals(0, fake.hurtApplications + fake.tickApplications
                + fake.damageArmorCalls + fake.hurtEntityCalls);
    }

    @Test
    void blockedHitOnAMobFiresNothingThroughTheHandler() {
        FakePlatform fake = new FakePlatform();
        Platform.setProvider(fake);

        // A real Mob entity with a null source: without the guard the
        // handler would dereference the source and throw; with it, nothing fires.
        net.minecraft.world.entity.Mob mob = FakePlatform.testMob(java.util.UUID.randomUUID());
        MobHurtTrigger.onAfterDamage(mob, null, 0f, 0f, true);

        assertEquals(0, fake.hurtApplications + fake.tickApplications
                + fake.damageArmorCalls + fake.hurtEntityCalls);
    }
}
