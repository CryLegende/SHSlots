package org.Cry_Legende.sHSlots;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class AnnonceTest {

    /** Un client modifié envoie jusqu'à 32 000 caractères : coupés avant le découpage en lignes, qui prenait 176 ms par clic. */
    @Test
    void unTexteGeantNeFigePasLeServeur() {
        String geant = "a ".repeat(16_000);
        assertEquals(Annonces.ANNONCE_MAX, Annonces.court(geant).length());
        assertTimeout(Duration.ofSeconds(1), () -> {
            for (int clic = 0; clic < 1_000; clic++) {
                PlaceholderHandler.splitMessageIntoLines(Annonces.court(geant), 40);
            }
        });
    }

    /** Tout ce qui s'affiche tient dans la longueur gardée. */
    @Test
    void uneAnnonceNormaleNEstPasCoupee() {
        String normale = "&6&lCASINO &7: machines à sous, roulette et tombola ".repeat(5).substring(0, 250);
        assertEquals(normale, Annonces.court(normale));
        assertArrayEquals(PlaceholderHandler.splitMessageIntoLines(normale, 40),
            PlaceholderHandler.splitMessageIntoLines(Annonces.court(normale), 40));
    }
}
