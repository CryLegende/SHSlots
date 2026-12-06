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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class PlayerDataManager {

    private final SHSlots plugin;
    private final File file;
    private FileConfiguration config;
    // Mode réseau : copie de la base partagée, lue à la place de users.yml (null en mode local)
    private volatile Map<String, String> networkLastMessages;
    private volatile Map<String, String> networkBlacklistDates;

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

    /** Mode réseau : derniers messages et dates de blacklist (par pseudo en minuscules) lus dans la base partagée. */
    public void useSnapshot(Map<String, String> lastMessages, Map<String, String> blacklistDates) {
        this.networkLastMessages = new ConcurrentHashMap<>(lastMessages);
        this.networkBlacklistDates = new ConcurrentHashMap<>(blacklistDates);
    }

    /** Mode réseau : dernier message écrit par ce serveur, visible avant la prochaine relecture de la base. */
    public void networkSetLastMessage(String lowerName, String message) {
        Map<String, String> map = networkLastMessages;
        if (map != null) map.put(lowerName, message);
    }

    /** Mode réseau : date de blacklist écrite par ce serveur (null pour l'effacer). */
    public void networkSetBlacklistDate(String lowerName, String date) {
        Map<String, String> map = networkBlacklistDates;
        if (map == null) return;
        if (date == null) map.remove(lowerName);
        else map.put(lowerName, date);
    }

    public void setLastMessage(String playerName, String message) {
        config.set(playerName.toLowerCase() + ".last_message", message);
        save();
    }

    public String getLastMessage(String playerName) {
        Map<String, String> network = networkLastMessages;
        if (network != null) {
            return network.getOrDefault(playerName.toLowerCase(), aucunMessage());
        }
        return config.getString(playerName.toLowerCase() + ".last_message", aucunMessage());
    }

    public void setBlacklistDate(String playerName) {
        String date = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
        config.set(playerName.toLowerCase() + ".blacklist_date", date);
        save();
    }

    public String getBlacklistDate(String playerName) {
        Map<String, String> network = networkBlacklistDates;
        if (network != null) {
            return network.getOrDefault(playerName.toLowerCase(), dateInconnue());
        }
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
