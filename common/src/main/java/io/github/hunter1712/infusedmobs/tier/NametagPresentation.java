package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Nametag presentation behind the Infusion seam: roll -> coloured text,
 * visibility, and the tracked-mob refresh scan.
 * <p>
 * The roll coordinator ({@link MobTierManager}) owns state; this module owns
 * how a roll is shown. Text formatting is pure (no mob, no level) so it is
 * unit-tested without bootstrap; only the refresh boundary scans server
 * levels and writes nametags.
 */
public final class NametagPresentation {

    /**
     * Last tag text this mod wrote per mob UUID. A mob's roll can change
     * (Bequest conversion) while its old tag is still on it; the stale tag
     * is recognised through this record instead of equality with the new
     * text. Pruned to live-tracked mobs on every {@link #refresh}.
     */
    private static final Map<UUID, String> LAST_GENERATED = new HashMap<>();

    private NametagPresentation() {}

    /** Roll -> coloured nametag text. Pure; no mob or level required. */
    static String text(Rolled rolled, List<String> abilityNames, String entityName) {
        String colour = switch (rolled) {
            case Rolled.Tiered tiered -> tiered.tier().colourCode();
            case Rolled.Split split -> split.tier().colourCode();
            default -> "§7";
        };
        if (abilityNames.isEmpty()) return colour + entityName;
        return colour + String.join("§7, ", abilityNames) + " §f" + entityName;
    }

    /** Base entity-type name for nametags. */
    static String entityTypeName(Mob mob) {
        return mob.getType().getDescription().getString();
    }

    /** Ability display names in input order. */
    static List<String> abilityNames(List<Ability> abilities) {
        return abilities.stream().map(Ability::name).toList();
    }

    /**
     * True when a powered roll may be presented: gate active and roll is
     * Tiered or Split. While gated nothing is written and existing
     * mod-written names are left in place (never stripped).
     */
    static boolean shouldPresent(boolean gateActive, Rolled rolled) {
        return gateActive && (rolled instanceof Rolled.Tiered || rolled instanceof Rolled.Split);
    }

    /** True when the current name is the mod-generated tag, not a player name. */
    static boolean shouldClear(String currentName, String generatedText) {
        return currentName != null && currentName.equals(generatedText);
    }

    /**
     * True when the mod tag may replace the current name: there is no name,
     * the current name is the tag now being written, or it is the tag this
     * mod wrote earlier ({@code lastGeneratedText}). A player-given name is
     * never overwritten.
     */
    static boolean shouldOverwrite(String currentName, String generatedText, String lastGeneratedText) {
        return currentName == null
                || shouldClear(currentName, generatedText)
                || currentName.equals(lastGeneratedText);
    }

    /** Writes (or clears) a mob's custom nametag per the visibility flag. */
    static void setNametag(Mob mob, String text, boolean show) {
        Component current = mob.getCustomName();
        String currentName = current == null ? null : current.getString();
        UUID id = mob.getUUID();
        boolean ours = currentName != null
                && shouldOverwrite(currentName, text, LAST_GENERATED.get(id));
        if (!show) {
            if (ours) {
                mob.setCustomName(null);
                mob.setCustomNameVisible(false);
            }
            if (currentName != null) LAST_GENERATED.remove(id);
            return;
        }
        if (currentName != null && !ours) {
            LAST_GENERATED.remove(id);
            return;
        }
        mob.setCustomName(Component.literal(text));
        mob.setCustomNameVisible(true);
        LAST_GENERATED.put(id, text);
    }

    /**
     * Drops the generated-tag record for a mob whose roll ended for good
     * (death/despawn clear both stores). Chunk-unload removal keeps the
     * record so a restored mob's tag is still recognised as ours.
     */
    static void forget(UUID id) {
        LAST_GENERATED.remove(id);
    }

    /** Clears every generated-tag record (server stop and test isolation). */
    static void clearRecords() {
        LAST_GENERATED.clear();
    }

    /**
     * Applies or removes nametags for all tracked mobs based on the current
     * visibility setting. Called when the toggle changes via command.
     * <p>
     * The server-level scan lives here, not in the roll coordinator: the
     * coordinator hands over its tracked snapshot and this module finds each
     * mob and applies (or clears) its nametag.
     */
    public static void refresh(MinecraftServer server, boolean show) {
        Map<UUID, Rolled> tracked = MobTierManager.trackedSnapshot();
        LAST_GENERATED.keySet().retainAll(tracked.keySet());
        for (Map.Entry<UUID, Rolled> entry : tracked.entrySet()) {
            Mob mob = MobTierManager.findMob(server, entry.getKey());
            if (mob == null) continue;
            Rolled rolled = entry.getValue();
            if (!shouldPresent(InfusionGate.isActive(mob), rolled)) {
                continue;  // Gated or nothing — write nothing, strip nothing.
            }
            List<Ability> abilities = AbilityRegistry.getAbilitiesByIds(rolled.abilityIds());
            String text = text(rolled, abilityNames(abilities), entityTypeName(mob));
            setNametag(mob, text, show);
        }
    }
}
