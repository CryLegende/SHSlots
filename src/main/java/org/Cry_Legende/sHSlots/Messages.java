package org.Cry_Legende.sHSlots;

import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Textes de messages.yml : sections messages, gui et dialogue, annonce (announcement.message et announcement.hover). Une
 * clé absente du fichier prend le texte du jar.
 */
final class Messages {

    private final YamlConfiguration yaml;

    private Messages(YamlConfiguration yaml) {
        this.yaml = yaml;
    }

    /** Lit messages.yml ; lève l'erreur YAML telle quelle pour que l'appelant garde l'ancien état. */
    static Messages load(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        // textes nouveaux du jar ajoutés au fichier du serveur ; le jar reste la valeur par défaut
        return new Messages(FichierConfig.charger(plugin, "messages.yml"));
    }

    /** Textes du jar seuls, quand messages.yml est illisible au démarrage. */
    static Messages defaults(JavaPlugin plugin) {
        return new Messages(YamlConfiguration.loadConfiguration(
            new InputStreamReader(plugin.getResource("messages.yml"), StandardCharsets.UTF_8)));
    }

    /** Texte du chemin, vide s'il n'existe ni dans le fichier ni dans le jar. */
    String string(String path) {
        String texte = yaml.getString(path);
        return texte == null ? "" : texte;
    }

    List<String> list(String path) {
        return yaml.getStringList(path);
    }
}
