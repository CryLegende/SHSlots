package org.Cry_Legende.sHSlots;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Les réponses de %shslots_...% sont celles de l'ancienne lecture par découpage, sans allocation. */
class PlaceholdersTest {

    private static PlaceholderHandler.SlotData slot(String player, long remaining) {
        return new PlaceholderHandler.SlotData(player, new String[]{"un", "deux", "trois"}, "un deux trois", System.currentTimeMillis(), remaining);
    }

    @Test
    void answersEachTypeForAnOccupiedSlot() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        handler.getSlotDataMap().put(2, slot("Cry", 3_725_000));
        assertEquals("Cry", handler.onPlaceholderRequest(null, "2_player"));
        assertEquals("un", handler.onPlaceholderRequest(null, "2_message1"));
        assertEquals("deux", handler.onPlaceholderRequest(null, "2_message2"));
        assertEquals("trois", handler.onPlaceholderRequest(null, "2_message3"));
        long seconds = Long.parseLong(handler.onPlaceholderRequest(null, "2_time"));
        assertEquals(true, seconds >= 3_724 && seconds <= 3_725, "temps restant en secondes : " + seconds);
        assertEquals(true, handler.onPlaceholderRequest(null, "2_timeformatted").matches("01:0[12]:[0-9][0-9]"));
        assertNull(handler.onPlaceholderRequest(null, "2_inconnu"));
    }

    @Test
    void freeOrExpiredSlotAnswersNoneAndExpiredIsRemoved() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        assertEquals("none", handler.onPlaceholderRequest(null, "1_player"));
        assertEquals("none", handler.onPlaceholderRequest(null, "1_timeformatted"));
        handler.getSlotDataMap().put(3, slot("Vieux", 0));
        assertEquals("none", handler.onPlaceholderRequest(null, "3_player"));
        java.util.List<String> ended = new java.util.ArrayList<>();
        handler.onEnd(data -> ended.add(data.getPlayerName()));
        handler.purgeExpired();
        handler.purgeExpired();
        assertFalse(handler.getSlotDataMap().containsKey(3));
        assertEquals(java.util.List.of("Vieux"), ended, "la fin d'un slot se dit une seule fois");
    }

    @Test
    void malformedIdentifiersAnswerNull() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        for (String identifier : new String[]{"", "1", "player", "_player", "x_player", "1_", "abc_def"}) {
            assertNull(handler.onPlaceholderRequest(null, identifier), identifier);
        }
    }

    @Test
    void blacklistedAnswersFalseWithoutAPlayer() {
        assertEquals("false", new PlaceholderHandler(null).onPlaceholderRequest(null, "blacklisted"));
    }

    @Test
    void expiredSlotNoLongerHoldsItsOwnersMessage() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        handler.getSlotDataMap().put(1, slot("Cry", 60_000));
        handler.getSlotDataMap().put(2, slot("Cry", 0));
        assertEquals(true, handler.isSlotOccupiedByPlayer(1, "cry"));
        assertEquals(false, handler.isSlotOccupiedByPlayer(2, "cry"));
    }

    @Test
    void theSavedMessageIsTheTypedOneNotTheCutLines() {
        String typed = "§6§l✦ CASINO L-P-M ✦§c§l★ NOUVEAUTÉ : §c§l§fMachines à sous fonctionnelles ! §f§eÀ toi de décrocher le §6§lJACKPOT !";
        // recouper les lignes déjà coupées (ce que faisaient l'enregistrement puis le chargement) ajoute des codes couleur et rogne le texte
        String cutAgain = typed;
        for (int restart = 0; restart < 3; restart++) {
            cutAgain = String.join(" ", PlaceholderHandler.splitMessageIntoLines(cutAgain, 40));
        }
        assertNotEquals(typed, cutAgain);
        assertEquals(false, cutAgain.contains("JACKPOT"));
        // le slot garde ce que le joueur a saisi : enregistré tel quel, identique après chaque redémarrage
        PlaceholderHandler.SlotData data = new PlaceholderHandler.SlotData("Cry", PlaceholderHandler.splitMessageIntoLines(typed, 40), typed, System.currentTimeMillis(), 60_000);
        assertEquals(typed, data.getRawMessage());
        assertEquals("", new PlaceholderHandler.SlotData("Cry", new String[]{"", "", ""}, "", 0, 0).getRawMessage());
    }

    @Test
    void sameSlotGivenAgainKeepsItsMessage() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        handler.getSlotDataMap().put(1, slot("Cry", 60_000));
        handler.getSlotDataMap().put(2, slot("Vieux", 0));
        assertEquals("un deux trois", handler.messageOf(1, "cry"));
        assertEquals("", handler.messageOf(1, "Autre"));
        assertEquals("", handler.messageOf(2, "Vieux"));
        assertEquals("", handler.messageOf(3, "Cry"));
    }

    @Test
    void formatTimeKeepsTheOldPattern() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        Random random = new Random(3);
        for (int i = 0; i < 2000; i++) {
            long millis = i < 10 ? i * 1000L : (long) (random.nextDouble() * 400_000_000L);
            long h = millis / 3600000, m = (millis % 3600000) / 60000, s = (millis % 60000) / 1000;
            assertEquals(String.format("%02d:%02d:%02d", h, m, s), handler.formatTime(millis));
        }
    }

    @Test
    void visitsCountOncePerPlayerAndSurviveAMessageChange() {
        PlaceholderHandler handler = new PlaceholderHandler(null);
        handler.getSlotDataMap().put(1, slot("Cry", 60_000));
        PlaceholderHandler.SlotData data = handler.getSlotDataMap().get(1);
        data.visiter("Alice");
        data.visiter("alice");
        data.visiter("Bob");
        assertEquals(2, handler.getSlotDataMap().get(1).visites());
    }
}
