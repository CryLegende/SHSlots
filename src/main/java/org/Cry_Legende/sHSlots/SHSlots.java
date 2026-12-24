package org.Cry_Legende.sHSlots;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.Socle;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class SHSlots extends JavaPlugin {

    /** Sections de config.yml qui sont des données du serveur : rien n'y est ajouté depuis le jar. */
    private static final String[] CONTENUS_CONFIG = {"blacklist"};
    private static final String SLOTS_DATA_FILE = "slots_data.json";
    private static final int SAVE_SECONDS = 60;

    // Textes de config.yml et messages.yml : codes § déjà posés par ChatColor, y compris les couleurs hexadécimales
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private volatile FileConfiguration config;
    private volatile Messages messages;
    private Ecrivain ecrivain;
    private PlaceholderHandler placeholderHandler;
    private Annonces annonces;
    private AdminGuiManager adminGuiManager;
    private PlayerDataManager playerDataManager;
    private Map<String, CommandData> awaitingResponse;

    /** slots_data.json a été lu : la mémoire peut le remplacer. */
    private boolean slotsLus;
    private int secondsSinceSave;
    private volatile int maxSlots;
    private volatile long delaiSaisieTicks;
    private volatile int longueurLigne;

    private List<String> announcementMessage;
    private String announcementHover;
    private String announcementClickCommand;
    private Son announcementSon;
    private Map<String, Son> sonsMenu = Map.of();
    private BukkitTask announcementTask;

    // Liste concurrente : lue par PlaceholderAPI depuis d'autres fils, modifiée par les commandes et le menu
    private volatile List<String> blacklistedPlayers = new CopyOnWriteArrayList<>();
    /** config.yml n'a pas pu être lu ou écrit : la blacklist en mémoire et celle du fichier se réunissent au rechargement suivant. */
    private volatile boolean blacklistPasEcrite;

    @Override
    public void onEnable() {
        Socle.demarrer(this);
        boolean configLue = true;
        try {
            config = FichierConfig.charger(this, "config.yml", CONTENUS_CONFIG);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe(enClair(e) + " (valeurs du jar utilisées ; après correction : /shslots reload)");
            config = YamlConfiguration.loadConfiguration(getTextResource("config.yml"));
            configLue = false;
        }
        try {
            messages = Messages.load(this);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe(enClair(e) + " (textes du jar utilisés)");
            messages = Messages.defaults(this);
        }

        // Lue depuis le thread du chat (asynchrone) et depuis les commandes
        awaitingResponse = new ConcurrentHashMap<>();

        this.ecrivain = new Ecrivain(getLogger());
        this.playerDataManager = new PlayerDataManager(this);
        this.adminGuiManager = new AdminGuiManager(this);
        this.placeholderHandler = new PlaceholderHandler(this);
        this.annonces = new Annonces(this);
        appliquerConfig();
        blacklistPasEcrite = !configLue;

        getCommand("slotmessage").setExecutor(annonces);
        getCommand("slotvisite").setExecutor(annonces);
        MainCommand mainCommand = new MainCommand(this, awaitingResponse, placeholderHandler);
        getCommand("shslots").setExecutor(mainCommand);
        getCommand("shslots").setTabCompleter(mainCommand);
        getServer().getPluginManager().registerEvents(annonces, this);
        getServer().getPluginManager().registerEvents(new ChatListener(this, awaitingResponse, placeholderHandler), this);
        getServer().getPluginManager().registerEvents(adminGuiManager, this);

        loadSlotsData();
        if (!placeholderHandler.register()) {
            getLogger().warning("Les placeholders %shslots_...% n'ont pas pu être enregistrés.");
        }

        // Fin des slots : le bilan des visites part au plus une seconde après
        placeholderHandler.onEnd(data -> {
            annonces.slotFini(data);
            saveSlotsData();
        });
        // Tant qu'un slot est pris, son temps restant et ses visites sont écrits chaque minute : une coupure nette du serveur
        // ne rend pas au sponsor les heures passées depuis la dernière modification
        getServer().getScheduler().runTaskTimer(this, () -> {
            placeholderHandler.purgeExpired();
            if (++secondsSinceSave >= SAVE_SECONDS && !placeholderHandler.getSlotDataMap().isEmpty()) {
                saveSlotsData();
            }
        }, 20L, 20L);
    }

    @Override
    public void onDisable() {
        if (annonces != null) {
            annonces.arreter();
        }
        if (placeholderHandler != null) {
            placeholderHandler.unregister();
        }
        // Rien à écrire si onEnable a échoué avant la lecture : une liste vide effacerait les slots enregistrés
        if (slotsLus) {
            saveSlotsData();
        }
        if (ecrivain != null) {
            ecrivain.fermer();
        }
    }

    /** Réglages de config.yml, avec les valeurs du jar pour ce qui y manque. */
    @Override
    public FileConfiguration getConfig() {
        return config;
    }

    /**
     * Relit config.yml et messages.yml. Les deux sont lus à part et ne remplacent l'état en cours que s'ils sont
     * valides ; sinon l'ancienne configuration reste active. Les slots (slots_data.json) et les derniers messages
     * (users.yml) ne sont pas touchés.
     */
    void reload() throws ReloadException {
        // La blacklist est relue aussi : ce qui vient d'y être ajouté doit déjà être dans le fichier
        ecrivain.attendre();
        String file = "config.yml";
        FileConfiguration loadedConfig;
        Messages loadedMessages;
        try {
            loadedConfig = FichierConfig.charger(this, file, CONTENUS_CONFIG);
            file = "messages.yml";
            loadedMessages = Messages.load(this);
        } catch (IOException | InvalidConfigurationException e) {
            throw new ReloadException(file, e);
        }
        config = loadedConfig;
        messages = loadedMessages;
        appliquerConfig();
    }

    /** Reprend tout ce qui est lu une fois dans les deux fichiers. */
    private void appliquerConfig() {
        maxSlots = config.getInt("max_slots");
        delaiSaisieTicks = Math.max(1, config.getInt("delai_saisie")) * 20L;
        longueurLigne = Math.max(1, config.getInt("longueur_ligne"));
        Map<String, Son> sons = new HashMap<>();
        for (String cle : List.of("navigation", "validation", "refus")) {
            Son son = Son.lire(config.getString("sons." + cle), getLogger(), "sons." + cle);
            if (son != null) {
                sons.put(cle, son);
            }
        }
        sonsMenu = sons;
        loadBlacklist();
        loadAnnouncement();
        startAnnouncementTask();
    }

    /** Fichier de configuration illisible pendant un reload. */
    static final class ReloadException extends Exception {

        final String file;
        final String detail;

        ReloadException(String file, Exception cause) {
            super(enClair(cause), cause);
            this.file = file;
            // La cause d'une erreur du socle dit la même chose sans le nom du fichier
            Throwable sansNom = cause.getCause() instanceof InvalidConfigurationException ? cause.getCause() : cause;
            this.detail = sansNom.getMessage() == null ? sansNom.toString() : sansNom.getMessage();
        }
    }

    /** Le fichier et la cause d'une lecture ratée (le socle les nomme en français ; sinon l'erreur du disque). */
    private static String enClair(Exception e) {
        return e instanceof InvalidConfigurationException ? e.getMessage() : e.toString();
    }

    // --- GETTERS ---

    Ecrivain ecrivain() {
        return ecrivain;
    }

    Annonces annonces() {
        return annonces;
    }

    AdminGuiManager getAdminGuiManager() {
        return adminGuiManager;
    }

    PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    PlaceholderHandler getPlaceholderHandler() {
        return placeholderHandler;
    }

    int getMaxSlots() {
        return maxSlots;
    }

    /** Caractères au plus par ligne du message d'un slot. */
    int getLongueurLigne() {
        return longueurLigne;
    }

    /** Texte de messages.yml, couleurs posées. */
    String texte(String chemin) {
        return ChatColor.translateAlternateColorCodes('&', messages.string(chemin));
    }

    /** Liste de textes de messages.yml, couleurs posées. */
    List<String> textes(String chemin) {
        return messages.list(chemin).stream().map(ligne -> ChatColor.translateAlternateColorCodes('&', ligne)).toList();
    }

    /** Son des menus d'administration (navigation, validation, refus), entendu par le joueur seul. */
    void sonMenu(String cle, Player joueur) {
        Son son = sonsMenu.get(cle);
        if (son != null) {
            son.jouer(joueur);
        }
    }

    /** Pseudos des joueurs connectés à ce serveur. */
    List<String> onlinePlayerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    // --- BLACKLIST ---

    List<String> getBlacklistedPlayers() {
        return blacklistedPlayers;
    }

    /** Ce pseudo est dans la blacklist (lisible depuis n'importe quel fil : PlaceholderAPI, chat). */
    boolean isBlacklisted(String playerName) {
        return blacklistedPlayers.contains(playerName.toLowerCase(Locale.ROOT));
    }

    private void loadBlacklist() {
        Set<String> noms = new LinkedHashSet<>();
        config.getStringList("blacklist").forEach(nom -> noms.add(nom.toLowerCase(Locale.ROOT)));
        boolean enPlus = blacklistPasEcrite && noms.addAll(blacklistedPlayers);
        blacklistedPlayers = new CopyOnWriteArrayList<>(noms);
        blacklistPasEcrite = false;
        if (enPlus) {
            saveBlacklist();
        }
    }

    /** Écrit la blacklist dans config.yml, à chaque changement. Le reste du fichier appartient au staff : il n'est pas réécrit. */
    void saveBlacklist() {
        List<String> noms = List.copyOf(blacklistedPlayers);
        Path fichier = getDataFolder().toPath().resolve("config.yml");
        ecrivain.faire(() -> {
            try {
                String texte = BlocYaml.avecListe(Files.readString(fichier, StandardCharsets.UTF_8), "blacklist", noms);
                Files.writeString(fichier, texte, StandardCharsets.UTF_8, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
                blacklistPasEcrite = false;
            } catch (IOException | InvalidConfigurationException e) {
                blacklistPasEcrite = true;
                getLogger().severe("Blacklist gardée en mémoire mais pas écrite dans config.yml (" + e.getMessage()
                    + ") : corrigez le fichier puis lancez /shslots reload.");
            }
        });
    }

    // --- SLOTS ---

    /** Client trop ancien pour la fenêtre : le prochain message du chat devient l'annonce, pendant delai_saisie secondes. */
    void attendreDansLeChat(Player player, int slot) {
        String name = player.getName();
        CommandData commandData = new CommandData(slot);
        CommandData previous = awaitingResponse.put(name, commandData);
        // L'ancien délai retirerait sinon la nouvelle attente avant sa fin
        if (previous != null) previous.cancelCountdown();
        BukkitRunnable countdown = new BukkitRunnable() {
            @Override
            public void run() {
                awaitingResponse.remove(name, commandData);
            }
        };
        countdown.runTaskLater(this, delaiSaisieTicks);
        commandData.setCountdownTask(countdown);
        player.sendMessage(texte("messages.enterMessageForSlot").replace("%slot%", String.valueOf(slot)));
    }

    /** L'annonce du slot de ce joueur, couleurs déjà posées : affichée, gardée et journalisée. */
    void enregistrerMessage(Player player, int slot, String message) {
        ActionLog.write(this, "messages", "Joueur: " + player.getName() + ", Slot: " + slot + ", Message: " + message);
        placeholderHandler.updateSlotMessage(slot, message);
        saveSlotsData();
        playerDataManager.setLastMessage(player.getName(), message);
        player.sendMessage(texte("messages.slotMessageSet"));
    }

    private void loadSlotsData() {
        Path file = getDataFolder().toPath().resolve(SLOTS_DATA_FILE);
        slotsLus = true;
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (JsonElement element : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject saved = element.getAsJsonObject();
                int slot = saved.get("slot").getAsInt();
                placeholderHandler.setSlotData(slot, saved.get("playerName").getAsString(), saved.get("message").getAsString(),
                    saved.get("time").getAsLong());
                if (saved.get("visitors") instanceof JsonArray visitors) {
                    visitors.forEach(visitor -> placeholderHandler.getSlotDataMap().get(slot).visiter(visitor.getAsString()));
                }
            }
        } catch (IOException | RuntimeException e) {
            Ecrivain.mettreDeCote(file, e, getLogger());
        }
    }

    /** Sauvegarde les slots, à chaque modification et chaque minute tant qu'il y en a. */
    void saveSlotsData() {
        secondsSinceSave = 0;
        JsonArray slots = new JsonArray();
        placeholderHandler.getSlotDataMap().forEach((number, data) -> {
            JsonObject slot = new JsonObject();
            slot.addProperty("slot", number);
            slot.addProperty("playerName", data.getPlayerName());
            slot.addProperty("message", data.getRawMessage());
            slot.addProperty("time", data.getRemainingTime());
            JsonArray visitors = new JsonArray();
            data.visiteurs().forEach(visitors::add);
            slot.add("visitors", visitors);
            slots.add(slot);
        });
        ecrivain.remplacer(getDataFolder().toPath().resolve(SLOTS_DATA_FILE), GSON.toJson(slots));
    }

    // --- ANNONCES ---

    /** Lit l'annonce : son et commande dans config.yml, textes dans messages.yml. */
    private void loadAnnouncement() {
        announcementMessage = textes("announcement.message");
        announcementHover = texte("announcement.hover");
        announcementClickCommand = config.getString("announcement.click_command", "");
        announcementSon = Son.lire(config.getString("announcement.sound"), getLogger(), "announcement.sound");
    }

    private void startAnnouncementTask() {
        if (announcementTask != null) {
            announcementTask.cancel();
            announcementTask = null;
        }
        long interval = config.getInt("announcement.interval") * 60L * 20L;
        if (interval <= 0) {
            return;
        }
        announcementTask = new BukkitRunnable() {
            private int currentSlotIndex = 0;

            @Override
            public void run() {
                List<Integer> activeSlots = getActiveSponsorSlots();
                if (activeSlots.isEmpty()) return;

                if (currentSlotIndex >= activeSlots.size()) {
                    currentSlotIndex = 0;
                }
                int slot = activeSlots.get(currentSlotIndex);
                currentSlotIndex++;

                PlaceholderHandler.SlotData data = placeholderHandler.getSlotDataMap().get(slot);
                if (data == null || data.getMessageLine(0).isEmpty()) return;

                announce(data.getPlayerName(), String.join(" ", data.getMessageLines()));
            }
        }.runTaskTimer(this, interval, interval);
    }

    /** Annonce un slot dans le chat de tous les joueurs de ce serveur, avec son son. */
    private void announce(String sponsor, String message) {
        HoverEvent<Component> hover = HoverEvent.showText(LEGACY.deserialize(announcementHover.replace("%sponsor%", sponsor)));
        ClickEvent click = ClickEvent.runCommand(announcementClickCommand.replace("%sponsor%", sponsor));
        List<Component> lines = new ArrayList<>();
        for (String line : announcementMessage) {
            lines.add(LEGACY.deserialize(line.replace("%sponsor%", sponsor).replace("%message%", message))
                .hoverEvent(hover).clickEvent(click));
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            lines.forEach(player::sendMessage);
            if (announcementSon != null) {
                announcementSon.jouer(player);
            }
        }
    }

    private List<Integer> getActiveSponsorSlots() {
        List<Integer> activeSlots = new ArrayList<>();
        for (int i = 1; i <= maxSlots; i++) {
            if (placeholderHandler.isSlotOccupiedWithMessage(i)) {
                activeSlots.add(i);
            }
        }
        return activeSlots;
    }
}
