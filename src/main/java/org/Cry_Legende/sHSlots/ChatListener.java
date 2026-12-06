package org.Cry_Legende.sHSlots;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatListener implements Listener {

    private final SHSlots plugin;
    private final Map<String, CommandData> awaitingResponse;
    private final PlaceholderHandler placeholderHandler;
    private final LogHandler logHandler;

    public ChatListener(SHSlots plugin, Map<String, CommandData> awaitingResponse, PlaceholderHandler placeholderHandler, LogHandler logHandler) {
        this.plugin = plugin;
        this.awaitingResponse = awaitingResponse;
        this.placeholderHandler = placeholderHandler;
        this.logHandler = logHandler;
    }

    // Priorité LOWEST pour capturer avant tout le monde
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String playerName = player.getName();

        // Retrait de la liste d'attente (atomique : l'événement est asynchrone)
        CommandData commandData = awaitingResponse.remove(playerName);
        if (commandData == null) return;
        commandData.cancelCountdown();

        // Slot retiré entre-temps (GUI admin, expiration) : le message part dans le chat normalement
        if (!placeholderHandler.isSlotOccupiedByPlayer(commandData.getSlot(), playerName)) return;

        // On annule pour ne pas que ça sorte dans le chat
        event.setCancelled(true);

        // Couleur
        String rawMessage = event.getMessage();
        String coloredMessage = ChatColor.translateAlternateColorCodes('&', rawMessage);

        // Journal SHLogs (écrit hors du thread principal)
        logHandler.logMessage(playerName, commandData.getSlot(), coloredMessage);

        // Le reste touche aux données partagées : thread principal
        Bukkit.getScheduler().runTask(plugin, () -> {
            NetworkSlots net = plugin.network();
            if (net != null) {
                saveNetworkMessage(net, player, commandData.getSlot(), coloredMessage);
                return;
            }

            // Mise à jour Placeholder
            placeholderHandler.updateSlotMessage(commandData.getSlot(), coloredMessage);
            plugin.saveSlotsData();

            // Sauvegarde "Dernier message" pour le GUI Admin
            plugin.getPlayerDataManager().setLastMessage(playerName, coloredMessage);

            player.sendMessage(plugin.getColoredMessage("messages.slotMessageSet", "§aVotre message a été défini avec succès."));
        });
    }

    /**
     * Mode réseau : le message est écrit dans la base partagée, d'où tous les serveurs le relisent. La saisie a lieu sur
     * le serveur où se trouve le joueur, qui n'est pas forcément celui où l'administrateur a donné le slot.
     */
    private void saveNetworkMessage(NetworkSlots net, Player player, int slot, String coloredMessage) {
        String playerName = player.getName();
        net.setMessage(slot, playerName, coloredMessage).whenComplete((written, error) -> plugin.runMain(() -> {
            if (error != null) {
                // la base ne répond pas : le joueur peut ressaisir son message pendant 2 minutes
                net.registerAwaiting(playerName, slot);
                player.sendMessage(plugin.networkMessage("database_error"));
            } else if (!written) {
                player.sendMessage(plugin.networkMessage("slot_lost"));
            } else {
                player.sendMessage(plugin.getColoredMessage("messages.slotMessageSet", "§aVotre message a été défini avec succès."));
            }
        }));
    }

    private static final Pattern DURATION = Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?|(\\d+)");

    /**
     * Analyse une chaîne de durée (ex: "1h30m10s", "5m", "30") et la convertit en millisecondes. Renvoie 0 pour un
     * texte qui n'est pas une durée (ou trop grande pour un long) : l'appelant la refuse.
     */
    public static long parseDuration(String durationStr) {
        try {
            // Nombre seul = secondes (la première alternative du motif le capturait en vide, soit 0)
            if (durationStr.matches("\\d+")) {
                return Math.multiplyExact(Long.parseLong(durationStr), 1000L);
            }
            Matcher matcher = DURATION.matcher(durationStr);
            if (!matcher.matches()) {
                return 0;
            }
            if (matcher.group(4) != null) {
                return Math.multiplyExact(Long.parseLong(matcher.group(4)), 1000L);
            }
            long hours = matcher.group(1) != null ? Math.multiplyExact(Long.parseLong(matcher.group(1)), 3600000L) : 0;
            long minutes = matcher.group(2) != null ? Math.multiplyExact(Long.parseLong(matcher.group(2)), 60000L) : 0;
            long seconds = matcher.group(3) != null ? Math.multiplyExact(Long.parseLong(matcher.group(3)), 1000L) : 0;
            return Math.addExact(Math.addExact(hours, minutes), seconds);
        } catch (ArithmeticException | NumberFormatException e) {
            return 0;
        }
    }
}