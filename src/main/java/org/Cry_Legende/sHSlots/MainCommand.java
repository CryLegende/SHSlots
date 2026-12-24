package org.Cry_Legende.sHSlots;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class MainCommand implements CommandExecutor, TabCompleter {

    private final SHSlots plugin;
    private final Map<String, CommandData> awaitingResponse;
    private final PlaceholderHandler placeholderHandler;

    public MainCommand(SHSlots plugin, Map<String, CommandData> awaitingResponse, PlaceholderHandler placeholderHandler) {
        this.plugin = plugin;
        this.awaitingResponse = awaitingResponse;
        this.placeholderHandler = placeholderHandler;
    }

    /** Sous-commandes d'administration, dans l'ordre de la ligne d'usage ; le nœud est shslots.admin.<nom>. */
    private static final List<String> SUBS = List.of("set", "rent", "remove", "blacklist", "menu", "list", "reload");

    private boolean can(CommandSender sender, String sub) {
        return sender.hasPermission("shslots.admin." + sub);
    }

    /** Sous-commandes que l'expéditeur peut utiliser. */
    private List<String> allowed(CommandSender sender) {
        List<String> allowed = new ArrayList<>();
        for (String sub : SUBS) {
            if (can(sender, sub)) allowed.add(sub);
        }
        return allowed;
    }

    /** « admin » est l'ancien nom de « menu ». */
    private static String canonical(String sub) {
        return sub.equals("admin") ? "menu" : sub;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<String> allowed = allowed(sender);
        if (allowed.isEmpty()) {
            sender.sendMessage(plugin.texte("messages.noPermission"));
            return true;
        }

        String subCommand = args.length == 0 ? "" : canonical(args[0].toLowerCase(Locale.ROOT));
        if (!allowed.contains(subCommand)) {
            sendUsage(sender, allowed);
            return true;
        }
        switch (subCommand) {
            case "set":
                handleSet(sender, args);
                break;
            case "rent":
                handleRent(sender, args);
                break;
            case "remove":
                handleRemove(sender, args);
                break;
            case "blacklist":
                handleBlacklist(sender, args);
                break;
            case "menu":
                if (sender instanceof Player) {
                    plugin.getAdminGuiManager().openMainAdminMenu((Player) sender);
                } else {
                    sender.sendMessage(plugin.texte("messages.playerOnly"));
                }
                break;
            case "list":
                handleList(sender);
                break;
            default:
                handleReload(sender);
                break;
        }
        return true;
    }

    /** Une ligne d'usage qui ne liste que les sous-commandes permises à l'expéditeur. */
    private void sendUsage(CommandSender sender, List<String> allowed) {
        sender.sendMessage(plugin.texte("messages.usage").replace("{commands}", String.join("|", allowed)));
    }

    private void handleReload(CommandSender sender) {
        try {
            plugin.reload();
            sender.sendMessage(plugin.texte("messages.reloaded"));
        } catch (SHSlots.ReloadException e) {
            plugin.getLogger().warning(e.getMessage() + " (l'ancienne configuration reste active)");
            sender.sendMessage(plugin.texte("messages.reload-failed").replace("{file}", e.file).replace("{error}", e.detail));
        }
    }

    /** Slots occupés : numéro, joueur, temps restant et message. */
    private void handleList(CommandSender sender) {
        purgeExpired(placeholderHandler, awaitingResponse);
        List<Integer> slots = new ArrayList<>(placeholderHandler.getSlotDataMap().keySet());
        java.util.Collections.sort(slots);
        if (slots.isEmpty()) {
            sender.sendMessage(plugin.texte("messages.listEmpty"));
            return;
        }
        sender.sendMessage(plugin.texte("messages.listHeader").replace("{count}", String.valueOf(slots.size())));
        for (int slot : slots) {
            PlaceholderHandler.SlotData data = placeholderHandler.getSlotDataMap().get(slot);
            if (data == null) continue;
            String message = String.join(" ", data.getMessageLines()).trim();
            sender.sendMessage(plugin.texte("messages.listLine")
                .replace("{slot}", String.valueOf(slot))
                .replace("{player}", data.getPlayerName())
                .replace("{time}", placeholderHandler.formatTime(data.getRemainingTime()))
                .replace("{message}", message.isEmpty() ? "-" : message));
        }
    }

    /** blacklist list : les joueurs de la blacklist avec la date de leur sanction. */
    private void handleBlacklistList(CommandSender sender) {
        List<String> blacklist = new ArrayList<>(plugin.getBlacklistedPlayers());
        if (blacklist.isEmpty()) {
            sender.sendMessage(plugin.texte("messages.blacklistListEmpty"));
            return;
        }
        java.util.Collections.sort(blacklist);
        sender.sendMessage(plugin.texte("messages.blacklistListHeader").replace("{count}", String.valueOf(blacklist.size())));
        for (String name : blacklist) {
            sender.sendMessage(plugin.texte("messages.blacklistListLine")
                .replace("{player}", name)
                .replace("{date}", plugin.getPlayerDataManager().getBlacklistDate(name)));
        }
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (args.length != 4) {
            sender.sendMessage(plugin.texte("messages.setUsage"));
            return;
        }

        int slot;
        try {
            slot = Integer.parseInt(args[1]);
            if (slot < 1 || slot > plugin.getMaxSlots()) {
                sender.sendMessage(plugin.texte("messages.invalidSlotNumber").replace("{max}", String.valueOf(plugin.getMaxSlots())));
                return;
            }
        } catch (NumberFormatException e) {
            sender.sendMessage(plugin.texte("messages.invalidSlotNumberFormat"));
            return;
        }

        // Durée absente, illisible ou nulle (« none » lu par un menu dont le slot vient d'expirer) : aucun slot n'est créé
        if (ChatListener.parseDuration(args[3]) <= 0) {
            sender.sendMessage(plugin.texte("messages.invalidDuration"));
            return;
        }

        Player targetPlayer = Bukkit.getPlayer(args[2]);
        if (targetPlayer == null) {
            sender.sendMessage(plugin.texte("messages.playerNotFound"));
            return;
        }
        // getPlayer accepte un début de pseudo : on garde le vrai pseudo, sinon le chat ne correspond jamais
        String targetPlayerName = targetPlayer.getName();
        if (plugin.isBlacklisted(targetPlayerName)) {
            sender.sendMessage(plugin.texte("messages.playerBlacklisted"));
            return;
        }

        purgeExpired(placeholderHandler, awaitingResponse);
        if (placeholderHandler.isSlotOccupied(slot) && !placeholderHandler.isSlotOccupiedByPlayer(slot, targetPlayerName)) {
            sender.sendMessage(plugin.texte("messages.slotOccupied"));
            return;
        }

        if (placeholderHandler.hasSlot(targetPlayerName) && !placeholderHandler.isSlotOccupiedByPlayer(slot, targetPlayerName)) {
            sender.sendMessage(plugin.texte("messages.alreadyOwnsSlot"));
            return;
        }

        giveSlot(targetPlayer, slot, args[3]);
    }

    /** Retire les slots expirés, et l'attente de message de ceux qui n'ont plus le leur. */
    static void purgeExpired(PlaceholderHandler slots, Map<String, CommandData> awaitingResponse) {
        slots.purgeExpired();
        awaitingResponse.forEach((name, waiting) -> {
            if (!slots.isSlotOccupiedByPlayer(waiting.getSlot(), name) && awaitingResponse.remove(name, waiting)) {
                waiting.cancelCountdown();
            }
        });
    }

    /**
     * rent <slot> <joueur> <temps> : le joueur réserve un slot libre et le paie (section rental de config.yml). Tout est
     * vérifié avant de prendre quoi que ce soit ; un refus est expliqué au joueur.
     */
    private void handleRent(CommandSender sender, String[] args) {
        if (args.length != 4) {
            sender.sendMessage(plugin.texte("messages.rentUsage"));
            return;
        }
        int slot;
        try {
            slot = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage(plugin.texte("messages.invalidSlotNumberFormat"));
            return;
        }
        if (slot < 1 || slot > plugin.getMaxSlots()) {
            sender.sendMessage(plugin.texte("messages.invalidSlotNumber").replace("{max}", String.valueOf(plugin.getMaxSlots())));
            return;
        }
        if (ChatListener.parseDuration(args[3]) <= 0) {
            sender.sendMessage(plugin.texte("messages.invalidDuration"));
            return;
        }
        // Pseudo exact : un début de pseudo ferait payer un autre joueur
        Player player = Bukkit.getPlayerExact(args[2]);
        if (player == null) {
            sender.sendMessage(plugin.texte("messages.playerNotFound"));
            return;
        }

        purgeExpired(placeholderHandler, awaitingResponse);
        if (plugin.isBlacklisted(player.getName())) {
            refuseRent(player, "messages.rentBlacklisted");
        } else if (placeholderHandler.hasSlot(player.getName())) {
            refuseRent(player, "messages.rentAlreadyOwns");
        } else if (placeholderHandler.isSlotOccupied(slot)) {
            refuseRent(player, "messages.rentOccupied");
        } else {
            Rental price = Rental.read(plugin.getConfig(), plugin.getLogger());
            Rental.Refusal refusal = price.pay(player);
            if (refusal == Rental.Refusal.MONEY) {
                refuseRent(player, "messages.rentNoMoney", price);
            } else if (refusal == Rental.Refusal.ITEM) {
                refuseRent(player, "messages.rentNoItem", price);
            } else if (refusal == Rental.Refusal.NO_ECONOMY) {
                plugin.getLogger().warning("Réservation impossible : aucune économie Vault.");
                refuseRent(player, "messages.rentUnavailable");
            } else {
                plugin.sonMenu("validation", player);
                giveSlot(player, slot, args[3]);
                ActionLog.write(plugin, "reservations", player.getName() + " -> réserve le slot " + slot + " pour " + args[3]
                    + " (" + number(price.money()) + " SHCoins" + (price.item() == null ? "" : ", " + price.amount() + " x " + price.item().getKey().getKey()) + ")");
            }
        }
    }

    private void refuseRent(Player player, String path) {
        player.sendMessage(plugin.texte(path));
        plugin.sonMenu("refus", player);
    }

    /** Refus pour un prix pas payé : {money}, {amount} et {item}, le nom de l'objet dans la langue du joueur. */
    private void refuseRent(Player player, String path, Rental price) {
        Component message = LegacyComponentSerializer.legacySection().deserialize(plugin.texte(path)
            .replace("{money}", number(price.money())).replace("{amount}", String.valueOf(price.amount())));
        if (price.item() != null) {
            message = message.replaceText(b -> b.matchLiteral("{item}").replacement(Component.translatable(price.item())));
        }
        player.sendMessage(message);
        plugin.sonMenu("refus", player);
    }

    /** « 50 000 ». */
    private static String number(double value) {
        return String.format(java.util.Locale.ROOT, "%,.0f", value).replace(',', ' ');
    }

    /** Donne le slot au joueur et lui demande l'annonce qu'il y affichera. */
    private void giveSlot(Player targetPlayer, int slot, String duration) {
        String targetPlayerName = targetPlayer.getName();
        // Le menu de réservation redonne son slot à un joueur qui veut changer son annonce : elle reste tant qu'il n'en écrit pas une autre
        placeholderHandler.setSlotData(slot, targetPlayerName, placeholderHandler.messageOf(slot, targetPlayerName),
            ChatListener.parseDuration(duration));
        plugin.saveSlotsData();
        CommandData previous = awaitingResponse.remove(targetPlayerName);
        if (previous != null) previous.cancelCountdown();
        plugin.annonces().demander(targetPlayer);
    }

    private void handleRemove(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(plugin.texte("messages.removeUsage"));
            return;
        }

        String targetPlayerName = args[1];
        purgeExpired(placeholderHandler, awaitingResponse);
        int slot = placeholderHandler.getSlotByPlayerName(targetPlayerName);

        if (slot == -1) {
            sender.sendMessage(plugin.texte("messages.playerNotInSlot"));
            return;
        }

        PlaceholderHandler.SlotData data = placeholderHandler.getSlotDataMap().get(slot);
        placeholderHandler.removeSlotData(slot);
        plugin.saveSlotsData();
        // Plus de message à attendre pour un slot retiré
        CommandData pending = data == null ? null : awaitingResponse.remove(data.getPlayerName());
        if (pending != null) pending.cancelCountdown();
        sender.sendMessage(plugin.texte("messages.playerRemoved"));
    }

    private void handleBlacklist(CommandSender sender, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("list")) {
            handleBlacklistList(sender);
            return;
        }
        if (args.length != 3 || (!args[1].equalsIgnoreCase("add") && !args[1].equalsIgnoreCase("remove"))) {
            sender.sendMessage(plugin.texte("messages.blacklistUsage"));
            return;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        String playerName = args[2].toLowerCase(Locale.ROOT);
        List<String> blacklist = plugin.getBlacklistedPlayers();

        if (action.equals("add")) {
            if (blacklist.contains(playerName)) {
                sender.sendMessage(plugin.texte("messages.blacklistAlreadyAdded"));
            } else {
                blacklist.add(playerName);
                plugin.saveBlacklist();
                // Sauvegarde date blacklist
                plugin.getPlayerDataManager().setBlacklistDate(playerName);

                sender.sendMessage(plugin.texte("messages.blacklistAdded"));
            }
        } else if (action.equals("remove")) {
            if (!blacklist.contains(playerName)) {
                sender.sendMessage(plugin.texte("messages.blacklistNotPresent"));
            } else {
                blacklist.remove(playerName);
                plugin.saveBlacklist();
                // Retrait date blacklist
                plugin.getPlayerDataManager().removeBlacklistDate(playerName);

                sender.sendMessage(plugin.texte("messages.blacklistRemoved"));
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        final List<String> completions = new ArrayList<>();
        List<String> allowed = allowed(sender);
        if (allowed.isEmpty()) {
            return completions;
        }

        // /shslots <subcommand>
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], allowed, completions);
            return completions;
        }
        String sub = canonical(args[0].toLowerCase(Locale.ROOT));
        if (!allowed.contains(sub)) {
            return completions;
        }
        // /shslots set|rent <slot> <player>
        if (args.length == 3 && (sub.equals("set") || sub.equals("rent"))) {
            StringUtil.copyPartialMatches(args[2], plugin.onlinePlayerNames(), completions);
        }
        // /shslots remove <player>
        else if (args.length == 2 && sub.equals("remove")) {
            List<String> playersWithSlots = placeholderHandler.getSlotDataMap().values().stream()
                .map(PlaceholderHandler.SlotData::getPlayerName)
                .collect(Collectors.toList());
            StringUtil.copyPartialMatches(args[1], playersWithSlots, completions);
        }
        // /shslots blacklist <add|remove|list>
        else if (args.length == 2 && sub.equals("blacklist")) {
            StringUtil.copyPartialMatches(args[1], Arrays.asList("add", "remove", "list"), completions);
        }
        // /shslots blacklist add <player>
        else if (args.length == 3 && sub.equals("blacklist") && args[1].equalsIgnoreCase("add")) {
            StringUtil.copyPartialMatches(args[2], plugin.onlinePlayerNames(), completions);
        }
        // /shslots blacklist remove <player>
        else if (args.length == 3 && sub.equals("blacklist") && args[1].equalsIgnoreCase("remove")) {
            StringUtil.copyPartialMatches(args[2], plugin.getBlacklistedPlayers(), completions);
        }

        return completions;
    }
}
