package org.Cry_Legende.sHSlots;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/** Écrit les fichiers du plugin hors du fil du jeu, un à la fois et dans l'ordre des demandes. */
final class Ecrivain {

    private static final int ATTENTE_SECONDES = 5;

    private final Logger journal;
    private final ExecutorService fil = Executors.newSingleThreadExecutor(tache -> {
        Thread thread = new Thread(tache, "SHSlots-Ecritures");
        thread.setDaemon(true);
        return thread;
    });

    Ecrivain(Logger journal) {
        this.journal = journal;
    }

    void faire(Runnable ecriture) {
        try {
            fil.execute(ecriture);
        } catch (RejectedExecutionException arrete) {
            ecriture.run();
        }
    }

    /** Remplace le fichier par ce texte, écrit à côté puis déplacé : un arrêt brutal ne laisse jamais un fichier tronqué. */
    void remplacer(Path fichier, String texte) {
        faire(() -> {
            Path temporaire = fichier.resolveSibling(fichier.getFileName() + ".tmp");
            try {
                // getBytes et non writeString : une moitié d'émoji envoyée par un client modifié empêcherait toute écriture
                Files.write(temporaire, texte.getBytes(StandardCharsets.UTF_8));
                try {
                    Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                journal.warning("Écriture de " + fichier.getFileName() + " impossible : " + e);
            }
        });
    }

    /** Fichier de données illisible : mis de côté (nom + « .corrompu ») avant que la prochaine écriture ne le remplace. */
    static void mettreDeCote(Path fichier, Exception cause, Logger journal) {
        Path copie = fichier.resolveSibling(fichier.getFileName() + ".corrompu");
        try {
            Files.copy(fichier, copie, StandardCopyOption.REPLACE_EXISTING);
            journal.severe(fichier.getFileName() + " illisible (" + cause + "), copié dans " + copie.getFileName());
        } catch (IOException e) {
            journal.severe(fichier.getFileName() + " illisible (" + cause + ") et impossible à copier : " + e);
        }
    }

    /** Attend que tout ce qui a été demandé soit écrit, {@value #ATTENTE_SECONDES} secondes au plus : avant de relire un fichier. */
    void attendre() {
        try {
            fil.submit(() -> { }).get(ATTENTE_SECONDES, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            journal.warning("Des fichiers sont encore en cours d'écriture après " + ATTENTE_SECONDES + " s.");
        }
    }

    /** Arrêt du plugin : finit ce qui est demandé, {@value #ATTENTE_SECONDES} secondes au plus. */
    void fermer() {
        fil.shutdown();
        try {
            if (!fil.awaitTermination(ATTENTE_SECONDES, TimeUnit.SECONDS)) {
                journal.warning("Des fichiers sont encore en cours d'écriture après " + ATTENTE_SECONDES + " s.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
