package org.Cry_Legende.sHSlots;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class EcrivainTest {

    @TempDir
    Path dossier;

    private static Logger muet() {
        Logger journal = Logger.getAnonymousLogger();
        journal.setLevel(Level.OFF);
        return journal;
    }

    @Test
    void laDerniereDemandeGagneMemeALArret() throws IOException {
        Path fichier = dossier.resolve("slots_data.json");
        Ecrivain ecrivain = new Ecrivain(muet());
        for (int i = 0; i <= 200; i++) ecrivain.remplacer(fichier, "[" + i + "]");
        ecrivain.fermer();
        assertEquals("[200]", Files.readString(fichier));
        assertFalse(Files.exists(dossier.resolve("slots_data.json.tmp")));
    }

    @Test
    void uneMoitieDEmojiNEmpechePasLEcriture() throws IOException {
        Path fichier = dossier.resolve("users.yml");
        Ecrivain ecrivain = new Ecrivain(muet());
        ecrivain.remplacer(fichier, "avant \ud83c après 🎰");
        ecrivain.fermer();
        assertEquals("avant ? après 🎰", Files.readString(fichier));
    }

    @Test
    void unFichierIllisibleEstMisDeCote() throws IOException {
        Path fichier = dossier.resolve("slots_data.json");
        Files.write(fichier, "[{\"slot\":1".getBytes(StandardCharsets.UTF_8));
        Ecrivain.mettreDeCote(fichier, new IOException("essai"), muet());
        assertEquals("[{\"slot\":1", Files.readString(dossier.resolve("slots_data.json.corrompu")));
    }
}
