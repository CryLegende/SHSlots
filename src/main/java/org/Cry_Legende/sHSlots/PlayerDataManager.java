package org.Cry_Legende.sHSlots;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.logging.Level;

public class PlayerDataManager {

    private final SHSlots plugin;
    private final File file;
    private FileConfiguration config;

    public PlayerDataManager(SHSlots plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "users.yml");
        load();
    }

    private void load() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    /** users.yml est écrit à côté puis déplacé : un arrêt brutal ne laisse jamais un fichier tronqué. */
    public void save() {
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            config.save(temp);
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Écriture de users.yml impossible : " + e.getMessage());
            temp.delete();
        }
    }

    public void setLastMessage(String playerName, String message) {
        config.set(playerName.toLowerCase() + ".last_message", message);
        save();
    }

    public String getLastMessage(String playerName) {
        return config.getString(playerName.toLowerCase() + ".last_message", aucunMessage());
    }

    public void setBlacklistDate(String playerName) {
        String date = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
        config.set(playerName.toLowerCase() + ".blacklist_date", date);
        save();
    }

    public String getBlacklistDate(String playerName) {
        return config.getString(playerName.toLowerCase() + ".blacklist_date", dateInconnue());
    }

    /** Texte du dernier message d'un joueur qui n'en a jamais écrit (messages.yml). */
    private String aucunMessage() {
        return plugin.messages().string("messages.noLastMessage", "Aucun message récent");
    }

    /** Texte de la date de sanction quand elle n'a pas été notée (messages.yml). */
    private String dateInconnue() {
        return plugin.messages().string("messages.unknownDate", "Date inconnue");
    }

    public void removeBlacklistDate(String playerName) {
        config.set(playerName.toLowerCase() + ".blacklist_date", null);
        save();
    }
}
