package org.Cry_Legende.sHSlots;

import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.logging.Logger;

/**
 * Son lu en config : « NOM [volume] [hauteur] », ancien nom (ENTITY_PLAYER_LEVELUP) ou clé
 * (minecraft:entity.player.levelup). Vide ou « none » = muet.
 */
record Son(Sound son, float volume, float hauteur) {

    /** Le son écrit dans cette option, ou null s'il est muet ou inconnu (la console le dit alors). */
    static Son lire(String texte, Logger journal, String option) {
        if (texte == null || texte.isBlank() || texte.strip().equalsIgnoreCase("none")) {
            return null;
        }
        String[] parties = texte.strip().split("\\s+");
        Sound son = NomsJeu.son(parties[0], journal, "config.yml, " + option);
        return son == null ? null : new Son(son, nombre(parties, 1), nombre(parties, 2));
    }

    /** Volume ou hauteur ; 1 quand la config n'a que le nom du son. */
    private static float nombre(String[] parties, int place) {
        try {
            return parties.length > place ? Float.parseFloat(parties[place]) : 1f;
        } catch (NumberFormatException e) {
            return 1f;
        }
    }

    /** Son entendu par ce joueur seul. */
    void jouer(Player joueur) {
        joueur.playSound(joueur.getLocation(), son, volume, hauteur);
    }
}
