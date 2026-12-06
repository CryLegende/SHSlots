package org.Cry_Legende.sHSlots;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Durée d'un slot : « 1h30m10s », « 5h », « 3600s », un nombre seul ; tout le reste vaut 0 (la commande le refuse). */
class DureeTest {

    @Test
    void readsTheFormsUsedByTheMenusAndTheStaff() {
        assertEquals(5 * 3_600_000L, ChatListener.parseDuration("5h"));
        assertEquals(3_600_000L + 30 * 60_000L + 10_000L, ChatListener.parseDuration("1h30m10s"));
        assertEquals(14_591_000L, ChatListener.parseDuration("14591s"));
        assertEquals(90_000L, ChatListener.parseDuration("90"));
        assertEquals(5 * 60_000L, ChatListener.parseDuration("5m"));
    }

    @Test
    void anythingElseIsZero() {
        // « none » + « s » : un menu dont le slot vient d'expirer ; « 1h30 » et « 5 h » : fautes de frappe
        for (String text : new String[]{"", "nones", "abc", "1h30", "5 h", "h", "-5s", "5H"}) {
            assertEquals(0L, ChatListener.parseDuration(text), text);
        }
    }

    @Test
    void tooLargeIsZeroNotAnException() {
        assertEquals(0L, ChatListener.parseDuration("99999999999999999999"));
        assertEquals(0L, ChatListener.parseDuration("9999999999999999h"));
        assertEquals(0L, ChatListener.parseDuration("9223372036854775807"));
    }
}
