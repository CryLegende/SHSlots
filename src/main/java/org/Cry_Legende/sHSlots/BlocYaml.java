package org.Cry_Legende.sHSlots;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Change une liste de premier niveau dans le texte d'un fichier YAML, sans toucher au reste : ni valeur, ni commentaire. */
final class BlocYaml {

    private BlocYaml() {
    }

    /**
     * Le texte avec cette liste, un élément par ligne. La clé absente est ajoutée à la fin.
     *
     * @throws InvalidConfigurationException si le fichier est illisible, ou si autre chose que la liste changerait
     */
    static String avecListe(String texte, String cle, List<String> valeurs) throws InvalidConfigurationException {
        YamlConfiguration avant = lire(texte);
        String nl = texte.contains("\r\n") ? "\r\n" : "\n";
        List<String> lignes = new ArrayList<>(Arrays.asList(texte.split("\\R", -1)));
        int debut = -1;
        for (int i = 0; i < lignes.size(); i++) {
            if (lignes.get(i).startsWith(cle + ":")) debut = i;
        }
        if (debut < 0) {
            while (!lignes.isEmpty() && lignes.getLast().isBlank()) lignes.removeLast();
            debut = lignes.size() + 1;
            lignes.addAll(List.of("", "", ""));
        }
        int fin = debut + 1;
        for (int i = fin; i < lignes.size(); i++) {
            String ligne = lignes.get(i);
            String contenu = ligne.strip();
            // Une ligne vide ou un commentaire ne finit pas la liste, mais n'en fait partie que si un élément suit
            if (contenu.isEmpty() || contenu.startsWith("#")) continue;
            if (!ligne.startsWith(" ") && !ligne.startsWith("-")) break;
            fin = i + 1;
        }
        List<String> bloc = new ArrayList<>();
        bloc.add(cle + ":" + (valeurs.isEmpty() ? " []" : ""));
        for (String valeur : valeurs) {
            bloc.add("  - '" + valeur.replace("'", "''") + "'");
        }
        lignes.subList(debut, fin).clear();
        lignes.addAll(debut, bloc);
        String resultat = String.join(nl, lignes);

        YamlConfiguration apres = lire(resultat);
        boolean juste = apres.getStringList(cle).equals(valeurs);
        avant.set(cle, null);
        apres.set(cle, null);
        if (!juste || !avant.saveToString().equals(apres.saveToString())) {
            throw new InvalidConfigurationException("la liste " + cle + " ne peut pas être changée sans toucher au reste du fichier");
        }
        return resultat;
    }

    private static YamlConfiguration lire(String texte) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().parseComments(false);
        try {
            yaml.loadFromString(texte);
        } catch (InvalidConfigurationException e) {
            throw new InvalidConfigurationException("le fichier est mal écrit, /shslots reload dit à quelle ligne", e);
        }
        return yaml;
    }
}
