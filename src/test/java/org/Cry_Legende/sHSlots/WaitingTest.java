package org.Cry_Legende.sHSlots;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Un joueur dont le slot a expiré n'attend plus de message : il peut en réserver un autre. */
class WaitingTest {

    private static PlaceholderHandler.SlotData slot(String player, long remaining) {
        return new PlaceholderHandler.SlotData(player, new String[]{"", "", ""}, System.currentTimeMillis(), remaining);
    }

    @Test
    void waitingEndsWithTheSlot() {
        PlaceholderHandler slots = new PlaceholderHandler(null);
        slots.getSlotDataMap().put(1, slot("Expire", 0));
        slots.getSlotDataMap().put(2, slot("Actif", 60_000));
        // Slot 3 repris par un autre joueur depuis
        slots.getSlotDataMap().put(3, slot("Nouveau", 60_000));
        Map<String, CommandData> waiting = new ConcurrentHashMap<>();
        waiting.put("Expire", new CommandData(1, "Expire", "5h"));
        waiting.put("Actif", new CommandData(2, "Actif", "5h"));
        waiting.put("Ancien", new CommandData(3, "Ancien", "5h"));

        MainCommand.purgeExpired(slots, waiting);

        assertEquals(java.util.Set.of("Actif"), waiting.keySet());
        assertEquals(java.util.Set.of(2, 3), slots.getSlotDataMap().keySet());
    }
}
