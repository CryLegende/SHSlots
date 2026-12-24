package org.Cry_Legende.sHSlots;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.Cry_Legende.socle.DialogBlindness;
import org.Cry_Legende.socle.ViaSupport;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Ce que le joueur fait de son slot : écrire son annonce dans une fenêtre avec aperçu ({@code /slotmessage}), ou dans le chat
 * sur un client trop ancien ; compter les visites ({@code /slotvisite}) ; lire ce compte quand le slot se termine.
 */
final class Annonces implements CommandExecutor, Listener {

    private static final String ESPACE = "shslots";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final Pattern PSEUDO = Pattern.compile("[.A-Za-z0-9_]{1,17}");
    private static final Pattern COMMANDE = Pattern.compile("\\[(/[^\\[\\]]+)]");
    private static final int LARGEUR = 300;
    /** Longueur d'une ligne de chat du jeu. Un client modifié envoie bien plus, et couper ce texte en lignes figerait le serveur. */
    static final int ANNONCE_MAX = 256;

    private final SHSlots plugin;
    private final DialogBlindness aveuglement;

    Annonces(SHSlots plugin) {
        this.plugin = plugin;
        this.aveuglement = new DialogBlindness(plugin, plugin.getConfig().getBoolean("aveugler-pendant-dialogues"));
    }

    void arreter() {
        aveuglement.shutdown();
    }

    private PlaceholderHandler slots() {
        return plugin.getPlaceholderHandler();
    }

    private String texte(String cle) {
        return plugin.texte("messages." + cle);
    }

    void dire(Player joueur, String cle) {
        dire(joueur, cle, 0);
    }

    /** Le message, où une [/commande] se clique. Vide : rien. */
    private void dire(Player joueur, String cle, int nombre) {
        String valeur = texte(cle).replace("{count}", String.valueOf(nombre));
        if (!valeur.isEmpty()) {
            joueur.sendMessage(LEGACY.deserialize(valeur).replaceText(b -> b.match(COMMANDE)
                    .replacement((trouve, morceau) -> morceau.clickEvent(ClickEvent.runCommand(trouve.group(1))))));
        }
    }

    /** Client assez récent pour les fenêtres (1.21.6) ; sans ViaVersion, tous les clients ont la version du serveur. */
    private boolean fenetrePossible(Player joueur) {
        try {
            return !Bukkit.getPluginManager().isPluginEnabled("ViaVersion") || ViaSupport.protocol(joueur) >= 771;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Demande l'annonce du slot de ce joueur : une fenêtre, ou le chat sur un client trop ancien. La fenêtre s'ouvre trois ticks
     * plus tard, après la fermeture du menu d'où vient la demande.
     */
    void demander(Player joueur) {
        int slot = slotDe(joueur.getName());
        if (slot < 0) {
            dire(joueur, "noSlot");
            return;
        }
        if (!fenetrePossible(joueur)) {
            plugin.attendreDansLeChat(joueur, slot);
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (present(joueur) && slots().isSlotOccupiedByPlayer(slot, joueur.getName())) {
                ouvrir(joueur, slot, slots().getSlotDataMap().get(slot).getRawMessage().replace('§', '&'));
            }
        }, 3L);
    }

    /** Ce joueur est toujours là, sur cette même connexion. */
    private static boolean present(Player joueur) {
        return Bukkit.getPlayer(joueur.getUniqueId()) == joueur;
    }

    private int slotDe(String pseudo) {
        int slot = slots().getSlotByPlayerName(pseudo);
        return slot >= 0 && slots().isSlotOccupiedByPlayer(slot, pseudo) ? slot : -1;
    }

    /** La fenêtre : l'aperçu de l'annonce telle qu'elle est écrite dans {@code texte}, le champ, puis les boutons. */
    private void ouvrir(Player joueur, int slot, String texte) {
        int max = plugin.getLongueurLigne() * 3;
        List<DialogBody> corps = new ArrayList<>();
        corps.add(bloc(plugin.textes("dialogue.lignes")));
        String annonce = ChatColor.translateAlternateColorCodes('&', texte).trim();
        List<String> lignesApercu = new ArrayList<>();
        for (String ligne : PlaceholderHandler.splitMessageIntoLines(annonce, plugin.getLongueurLigne())) {
            if (!ligne.isEmpty()) {
                lignesApercu.add("§7" + ligne);
            }
        }
        corps.add(bloc(lignesApercu.isEmpty() ? List.of(texte("dialogueVide")) : lignesApercu));
        TextDialogInput.Builder champ = DialogInput.text("message", LEGACY.deserialize(texte("dialogueChamp")))
                .width(LARGEUR).maxLength(max);
        if (!texte.isEmpty()) {
            // le client refuse (et déconnecte) un texte initial plus long que la limite
            champ.initial(texte.length() > max ? texte.substring(0, max) : texte);
        }
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty()))
                .canCloseWithEscape(true).body(corps).inputs(List.of(champ.build())).build();
        ActionButton enregistrer = bouton("dialogueEnregistrer", slot, "enregistrer");
        ActionButton apercu = bouton("dialogueApercu", slot, "apercu");
        ActionButton plusTard = bouton("dialoguePlusTard", slot, "plustard");
        aveuglement.show(joueur, Dialog.create(f -> f.empty().base(base)
                .type(DialogType.multiAction(List.of(enregistrer, apercu), plusTard, 2))));
    }

    /** Des lignes l'une sous l'autre, sans le vide que le jeu met entre deux paragraphes. */
    private static DialogBody bloc(List<String> lignes) {
        List<Component> composants = new ArrayList<>(lignes.size());
        for (String ligne : lignes) {
            composants.add(LEGACY.deserialize(ligne));
        }
        return DialogBody.plainMessage(Component.join(JoinConfiguration.newlines(), composants), LARGEUR);
    }

    private ActionButton bouton(String cle, int slot, String action) {
        return ActionButton.builder(LEGACY.deserialize(texte(cle)))
                .action(DialogAction.customClick(Key.key(ESPACE, slot + "/" + action), null)).build();
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent evenement) {
        Key cle = evenement.getIdentifier();
        if (!ESPACE.equals(cle.namespace()) || !(evenement.getCommonConnection() instanceof PlayerGameConnection jeu)) {
            return;
        }
        String[] parties = cle.value().split("/", -1);
        if (parties.length != 2) {
            return;
        }
        String lu = "";
        DialogResponseView reponse = evenement.getDialogResponseView();
        if (reponse != null && reponse.getText("message") != null) {
            lu = reponse.getText("message");
        }
        String message = court(lu.replace("§", "").replace('\n', ' ').trim());
        Player joueur = jeu.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> repondre(joueur, parties[0], parties[1], message));
    }

    static String court(String texte) {
        if (texte.length() <= ANNONCE_MAX) {
            return texte;
        }
        // un émoji compte pour deux : il n'est pas coupé en son milieu
        return texte.substring(0, Character.isHighSurrogate(texte.charAt(ANNONCE_MAX - 1)) ? ANNONCE_MAX - 1 : ANNONCE_MAX);
    }

    private void repondre(Player joueur, String numero, String action, String message) {
        if (!present(joueur)) {
            return;
        }
        int slot = slotDe(joueur.getName());
        if (slot < 0 || !String.valueOf(slot).equals(numero)) {
            aveuglement.close(joueur);
            dire(joueur, "slotNoLongerOccupied");
            return;
        }
        if (action.equals("apercu")) {
            ouvrir(joueur, slot, message);
            return;
        }
        aveuglement.close(joueur);
        if (action.equals("enregistrer") && !message.isEmpty()) {
            // en commande, au nom du joueur : elle passe par les mêmes filtres que s'il l'avait tapée
            joueur.chat("/slotmessage " + message);
        } else {
            dire(joueur, "slotLater");
        }
    }

    /** Enregistre l'annonce du joueur, sauf s'il est rendu muet ou interdit de slots. Fil principal. */
    private void enregistrer(Player joueur, String message) {
        if (plugin.isBlacklisted(joueur.getName())) {
            dire(joueur, "annonceBlacklisted");
            return;
        }
        siPasMuet(joueur, () -> {
            int slot = slotDe(joueur.getName());
            if (slot < 0) {
                dire(joueur, "noSlot");
                return;
            }
            plugin.enregistrerMessage(joueur, slot, ChatColor.translateAlternateColorCodes('&', court(message)));
        });
    }

    /** Un joueur rendu muet par LiteBans n'écrit pas d'annonce. La lecture est une requête : hors du fil principal. */
    private void siPasMuet(Player joueur, Runnable suite) {
        Plugin liteBans = Bukkit.getPluginManager().getPlugin("LiteBans");
        if (liteBans == null || !liteBans.isEnabled()) {
            suite.run();
            return;
        }
        UUID id = joueur.getUniqueId();
        InetSocketAddress adresse = joueur.getAddress();
        String ip = adresse == null || adresse.getAddress() == null ? null : adresse.getAddress().getHostAddress();
        ClassLoader chargeur = liteBans.getClass().getClassLoader();
        Consumer<Boolean> reponse = muet -> {
            if (!present(joueur)) {
                return;
            }
            if (muet) {
                dire(joueur, "muted");
            } else {
                suite.run();
            }
        };
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean muet = false;
            try {
                Class<?> api = Class.forName("litebans.api.Database", true, chargeur);
                Method base = api.getMethod("get");
                muet = (boolean) api.getMethod("isPlayerMuted", UUID.class, String.class).invoke(base.invoke(null), id, ip);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "Lecture du mute impossible dans LiteBans", e);
            }
            boolean lu = muet;
            Bukkit.getScheduler().runTask(plugin, () -> reponse.accept(lu));
        });
    }

    @Override
    public boolean onCommand(CommandSender expediteur, Command commande, String label, String[] args) {
        if (!(expediteur instanceof Player joueur)) {
            return true;
        }
        if (commande.getName().equalsIgnoreCase("slotvisite")) {
            if (args.length == 1 && PSEUDO.matcher(args[0]).matches()) {
                visiter(joueur, args[0]);
            }
            return true;
        }
        if (args.length == 0) {
            demander(joueur);
        } else {
            enregistrer(joueur, String.join(" ", args));
        }
        return true;
    }

    /** Compte la visite (une fois par joueur, ni le propriétaire ni son île) puis emmène sur l'île du sponsor. */
    private void visiter(Player joueur, String sponsor) {
        int slot = slotDe(sponsor);
        if (slot >= 0 && !sponsor.equalsIgnoreCase(joueur.getName()) && !memeIle(joueur, sponsor)) {
            slots().getSlotDataMap().get(slot).visiter(joueur.getName());
        }
        String suite = plugin.getConfig().getString("clics.commande", "").replace("%sponsor%", sponsor);
        if (!suite.isEmpty()) {
            joueur.chat("/" + suite);
        }
    }

    /** Les deux joueurs ont la même valeur du placeholder d'île (le chef de leur île) : la visite ne compte pas. */
    private boolean memeIle(Player joueur, String sponsor) {
        String placeholder = plugin.getConfig().getString("clics.placeholder-ile", "");
        OfflinePlayer proprietaire = Bukkit.getOfflinePlayerIfCached(sponsor);
        if (placeholder.isEmpty() || proprietaire == null) {
            return false;
        }
        String mien = PlaceholderAPI.setPlaceholders(joueur, placeholder);
        String sien = PlaceholderAPI.setPlaceholders(proprietaire, placeholder);
        return !mien.isEmpty() && !mien.contains("%") && !mien.equalsIgnoreCase("none") && !mien.equalsIgnoreCase("N/A")
                && mien.equals(sien);
    }

    /** Le slot est terminé : son joueur lit combien de personnes sont venues, tout de suite ou à sa prochaine connexion. */
    void slotFini(PlaceholderHandler.SlotData data) {
        Player joueur = Bukkit.getPlayerExact(data.getPlayerName());
        if (joueur != null) {
            bilan(joueur, data.visites());
        } else {
            plugin.getPlayerDataManager().setBilan(data.getPlayerName(), data.visites());
        }
    }

    private void bilan(Player joueur, int visites) {
        String cle = visites == 0 ? "slotEndedNone" : visites == 1 ? "slotEndedOne" : "slotEnded";
        dire(joueur, cle, visites);
        String commande = plugin.getConfig().getString("clics.recommencer", "");
        String bouton = texte("slotAgain");
        if (!commande.isEmpty() && !bouton.isEmpty()) {
            joueur.sendMessage(LEGACY.deserialize(bouton).clickEvent(ClickEvent.runCommand(commande)));
        }
    }

    @EventHandler
    public void connexion(PlayerJoinEvent evenement) {
        Player joueur = evenement.getPlayer();
        if (plugin.getPlayerDataManager().bilan(joueur.getName()) < 0) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int visites = plugin.getPlayerDataManager().bilan(joueur.getName());
            if (present(joueur) && visites >= 0) {
                plugin.getPlayerDataManager().setBilan(joueur.getName(), -1);
                bilan(joueur, visites);
            }
        }, 100L);
    }
}
