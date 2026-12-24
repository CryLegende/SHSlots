package org.Cry_Legende.sHSlots;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Changer la blacklist ne touche à rien d'autre dans config.yml. */
class BlocYamlTest {

    private static final String FICHIER = """
        # En-tête du staff
        max_slots: 3   # trois slots

        announcement:
          interval: 15

        # Joueurs interdits d'utiliser les slots.
        blacklist: []

        # Après
        sons:
          refus: "ENTITY_VILLAGER_NO 0.6 1"
        """;

    private static List<String> lue(String texte) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(texte);
        return yaml.getStringList("blacklist");
    }

    @Test
    void ajouteEtRetireSansToucherAuReste() throws InvalidConfigurationException {
        String un = BlocYaml.avecListe(FICHIER, "blacklist", List.of("toto", "0123", "yes", ".bedrock_1"));
        assertEquals(List.of("toto", "0123", "yes", ".bedrock_1"), lue(un));
        assertEquals(FICHIER.replace("blacklist: []\n", "blacklist:\n  - 'toto'\n  - '0123'\n  - 'yes'\n  - '.bedrock_1'\n"), un);
        assertEquals(FICHIER, BlocYaml.avecListe(un, "blacklist", List.of()));
    }

    @Test
    void listeEcriteParLeStaffOuParBukkit() throws InvalidConfigurationException {
        String collee = "a: 1\nblacklist:\n- toto\n# en bas\n- titi\nb: 2\n";
        assertEquals("a: 1\nblacklist:\n  - 'toto'\nb: 2\n", BlocYaml.avecListe(collee, "blacklist", List.of("toto")));
        String enLigne = "blacklist: [toto,\n  titi]\nb: 2\n";
        assertEquals("blacklist:\n  - 'x'\nb: 2\n", BlocYaml.avecListe(enLigne, "blacklist", List.of("x")));
        String windows = "a: 1\r\nblacklist: []\r\nb: 2\r\n";
        assertEquals("a: 1\r\nblacklist:\r\n  - 'x'\r\nb: 2\r\n", BlocYaml.avecListe(windows, "blacklist", List.of("x")));
    }

    @Test
    void cleAbsenteAjouteeALaFin() throws InvalidConfigurationException {
        String sans = "a: 1\n";
        assertEquals("a: 1\n\nblacklist:\n  - 'x'\n", BlocYaml.avecListe(sans, "blacklist", List.of("x")));
    }

    @Test
    void unFichierIllisibleNEstPasTouche() {
        String casse = "a: 1\n b: [2\nblacklist:\n- toto\n";
        assertThrows(InvalidConfigurationException.class, () -> BlocYaml.avecListe(casse, "blacklist", List.of("x")));
    }
}
