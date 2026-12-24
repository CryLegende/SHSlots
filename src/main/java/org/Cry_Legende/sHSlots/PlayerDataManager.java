package org.Cry_Legende.sHSlots;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** users.yml : dernier message, date de sanction et bilan pas encore lu de chaque joueur. Fil principal. */
public class PlayerDataManager {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final SHSlots plugin;
    private final Path file;
    private final YamlConfiguration config = new YamlConfiguration();

    public PlayerDataManager(SHSlots plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("users.yml");
        if (Files.exists(file)) {
            try {
                config.load(file.toFile());
            } catch (IOException | InvalidConfigurationException e) {
                Ecrivain.mettreDeCote(file, e, plugin.getLogger());
            }
        }
    }

    private void set(String playerName, String key, Object value) {
        config.set(playerName.toLowerCase(Locale.ROOT) + "." + key, value);
        plugin.ecrivain().remplacer(file, config.saveToString());
    }

    private String get(String playerName, String key, String textIfNone) {
        String value = config.getString(playerName.toLowerCase(Locale.ROOT) + "." + key);
        return value != null ? value : plugin.texte(textIfNone);
    }

    public void setLastMessage(String playerName, String message) {
        set(playerName, "last_message", message);
    }

    public String getLastMessage(String playerName) {
        return get(playerName, "last_message", "messages.noLastMessage");
    }

    public void setBlacklistDate(String playerName) {
        set(playerName, "blacklist_date", LocalDateTime.now().format(DATE));
    }

    public String getBlacklistDate(String playerName) {
        return get(playerName, "blacklist_date", "messages.unknownDate");
    }

    public void removeBlacklistDate(String playerName) {
        set(playerName, "blacklist_date", null);
    }

    /** Visites du dernier slot terminé pendant l'absence du joueur, pas encore lues ; -1 quand il n'y a rien. */
    public int bilan(String playerName) {
        return config.getInt(playerName.toLowerCase(Locale.ROOT) + ".bilan", -1);
    }

    public void setBilan(String playerName, int visites) {
        set(playerName, "bilan", visites < 0 ? null : visites);
    }
}
