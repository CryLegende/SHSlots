package org.Cry_Legende.sHSlots;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Menus d'administration : blacklist et slots occupés. Chaque case retient ce que son clic fait, avec le joueur ou le slot
 * qu'elle montrait : ni les textes de messages.yml ni un slot repris entre-temps ne changent la cible du clic.
 */
public class AdminGuiManager implements Listener {

    private static final int[] INNER_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43};

    private final SHSlots plugin;

    public AdminGuiManager(SHSlots plugin) {
        this.plugin = plugin;
    }

    /** Un menu ouvert et l'action de chacune de ses cases. */
    private static final class Menu implements InventoryHolder {
        private final Map<Integer, Consumer<Player>> actions = new HashMap<>();
        private final Inventory inventory;

        Menu(int size, String title) {
            this.inventory = Bukkit.createInventory(this, size, title);
        }

        void button(int slot, ItemStack item, Consumer<Player> action) {
            inventory.setItem(slot, item);
            actions.put(slot, action);
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    // --- MENUS ---

    public void openMainAdminMenu(Player player) {
        Menu menu = new Menu(27, plugin.texte("gui.main.title"));
        fillBorders(menu.inventory);
        menu.button(11, createItem(Material.RED_NETHER_BRICK_WALL, "gui.main.blacklist_button"),
            allowed(p -> openBlacklistMenu(p, 1), "navigation", "blacklist"));
        menu.button(15, createItem(Material.BEACON, "gui.main.slots_button"),
            allowed(this::openSlotsListMenu, "navigation"));
        player.openInventory(menu.inventory);
    }

    private void openBlacklistMenu(Player player, int wanted) {
        List<String> names = List.copyOf(plugin.getBlacklistedPlayers());
        int pages = pages(names.size());
        int page = Math.clamp(wanted, 1, pages);
        Menu menu = new Menu(54, title("gui.blacklist.title", page, pages));
        fillBorders(menu.inventory);

        for (int i = 0; i < INNER_SLOTS.length && start(page) + i < names.size(); i++) {
            String name = names.get(start(page) + i);
            List<String> lore = new ArrayList<>();
            for (String line : plugin.textes("gui.blacklist.skull_lore")) {
                lore.add(line.replace("%date%", plugin.getPlayerDataManager().getBlacklistDate(name))
                    .replace("%last_message%", plugin.getPlayerDataManager().getLastMessage(name)));
            }
            menu.button(INNER_SLOTS[i], head(null, name, "§c" + name, lore), allowed(p -> {
                plugin.getBlacklistedPlayers().remove(name);
                plugin.saveBlacklist();
                plugin.getPlayerDataManager().removeBlacklistDate(name);
                p.sendMessage(plugin.texte("messages.blacklistRemoved"));
                openBlacklistMenu(p, page);
            }, "validation", "blacklist"));
        }

        // La dernière case est prise par le retour : la page suivante est juste à côté
        navigation(menu, page, pages, 52, next -> openBlacklistMenu(player, next));
        menu.button(49, createItem(Material.EMERALD, "gui.blacklist.add_button"),
            allowed(p -> openOnlinePlayersMenu(p, 1), "navigation", "blacklist"));
        menu.button(53, createItem(Material.BARRIER, "gui.blacklist.back_button"), allowed(this::openMainAdminMenu, "navigation"));
        player.openInventory(menu.inventory);
    }

    private void openOnlinePlayersMenu(Player player, int wanted) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.removeIf(p -> plugin.isBlacklisted(p.getName()));
        int pages = pages(online.size());
        int page = Math.clamp(wanted, 1, pages);
        Menu menu = new Menu(54, title("gui.online_players.title", page, pages));
        fillBorders(menu.inventory);

        for (int i = 0; i < INNER_SLOTS.length && start(page) + i < online.size(); i++) {
            Player target = online.get(start(page) + i);
            String name = target.getName();
            menu.button(INNER_SLOTS[i], head(target.getUniqueId(), name, "§a" + name, plugin.textes("gui.online_players.skull_lore")),
                allowed(p -> {
                    blacklist(name);
                    p.sendMessage(plugin.texte("messages.blacklistAdded"));
                    openOnlinePlayersMenu(p, page);
                }, "validation", "blacklist"));
        }

        navigation(menu, page, pages, 53, next -> openOnlinePlayersMenu(player, next));
        menu.button(49, createItem(Material.PAPER, "gui.slot_details.back_button"),
            allowed(p -> openBlacklistMenu(p, 1), "navigation", "blacklist"));
        player.openInventory(menu.inventory);
    }

    private void openSlotsListMenu(Player player) {
        Menu menu = new Menu(27, plugin.texte("gui.slots_list.title"));
        fillBorders(menu.inventory);

        int maxSlots = plugin.getMaxSlots();
        int[] positions = (maxSlots > 3) ? new int[]{10, 11, 12, 13, 14, 15, 16} : new int[]{11, 13, 15};
        for (int number = 1; number <= Math.min(maxSlots, positions.length); number++) {
            int slotId = number;
            PlaceholderHandler.SlotData data = plugin.getPlaceholderHandler().getSlotDataMap().get(slotId);
            if (data != null && data.getRemainingTime() > 0) {
                String name = plugin.texte("gui.slots_list.item_occupied.name")
                    .replace("%slot%", String.valueOf(slotId)).replace("%player%", data.getPlayerName());
                menu.button(positions[number - 1], head(null, data.getPlayerName(), name, lore("gui.slots_list.item_occupied.lore", data)),
                    allowed(p -> openSlotDetailsMenu(p, slotId), "navigation"));
            } else {
                menu.inventory.setItem(positions[number - 1], item(Material.LIME_STAINED_GLASS_PANE,
                    plugin.texte("gui.slots_list.item_free.name").replace("%slot%", String.valueOf(slotId)),
                    plugin.textes("gui.slots_list.item_free.lore")));
            }
        }

        menu.button(22, createItem(Material.PAPER, "gui.slot_details.back_button"), allowed(this::openMainAdminMenu, "navigation"));
        player.openInventory(menu.inventory);
    }

    private void openSlotDetailsMenu(Player player, int slotId) {
        PlaceholderHandler.SlotData data = plugin.getPlaceholderHandler().getSlotDataMap().get(slotId);
        if (data == null || data.getRemainingTime() <= 0) {
            player.sendMessage(plugin.texte("messages.slotNoLongerOccupied"));
            openSlotsListMenu(player);
            return;
        }
        String owner = data.getPlayerName();
        Menu menu = new Menu(27, plugin.texte("gui.slot_details.title").replace("%slot%", String.valueOf(slotId)));
        fillBorders(menu.inventory);
        menu.inventory.setItem(13, head(null, owner, plugin.texte("gui.slot_details.info_item.name"),
            lore("gui.slot_details.info_item.lore", data)));

        menu.button(11, createItem(Material.TNT, "gui.slot_details.delete_button"), allowed(p -> {
            if (free(p, slotId, owner)) {
                p.sendMessage(plugin.texte("messages.slotFreed"));
            }
            openSlotsListMenu(p);
        }, null, "remove"));
        menu.button(15, createItem(Material.REDSTONE_BLOCK, "gui.slot_details.blacklist_button"), allowed(p -> {
            if (free(p, slotId, owner)) {
                blacklist(owner);
                p.sendMessage(plugin.texte("messages.slotFreedBlacklisted").replace("{player}", owner));
            }
            openSlotsListMenu(p);
        }, null, "remove", "blacklist"));
        menu.button(22, createItem(Material.PAPER, "gui.slot_details.back_button"), allowed(this::openSlotsListMenu, "navigation"));
        player.openInventory(menu.inventory);
    }

    /** Libère ce slot s'il est encore à ce joueur : il a pu se terminer et être repris depuis l'ouverture du menu. */
    private boolean free(Player staff, int slotId, String owner) {
        if (!plugin.getPlaceholderHandler().isSlotOccupiedByPlayer(slotId, owner)) {
            staff.sendMessage(plugin.texte("messages.slotNoLongerOccupied"));
            plugin.sonMenu("refus", staff);
            return false;
        }
        plugin.getPlaceholderHandler().removeSlotData(slotId);
        plugin.saveSlotsData();
        plugin.sonMenu("validation", staff);
        return true;
    }

    private void blacklist(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (plugin.getBlacklistedPlayers().contains(key)) return;
        plugin.getBlacklistedPlayers().add(key);
        plugin.saveBlacklist();
        plugin.getPlayerDataManager().setBlacklistDate(name);
    }

    // --- CLICS ---

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Menu menu)) return;
        event.setCancelled(true);
        // Un clic dans l'inventaire du joueur ne déclenche rien
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        Consumer<Player> action = menu.actions.get(event.getSlot());
        if (action != null && event.getWhoClicked() instanceof Player player) {
            action.accept(player);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Menu) {
            event.setCancelled(true);
        }
    }

    /**
     * L'action d'un bouton avec son son (section sons de config.yml ; null quand l'action joue le sien), refusée à qui n'a
     * pas le droit des sous-commandes qui lui correspondent.
     */
    private Consumer<Player> allowed(Consumer<Player> action, String sound, String... subCommands) {
        return player -> {
            for (String sub : subCommands) {
                if (!player.hasPermission("shslots.admin." + sub)) {
                    plugin.sonMenu("refus", player);
                    return;
                }
            }
            plugin.sonMenu(sound, player);
            action.accept(player);
        };
    }

    // --- HELPERS ---

    private static int pages(int count) {
        return Math.max(1, Math.ceilDiv(count, INNER_SLOTS.length));
    }

    private static int start(int page) {
        return (page - 1) * INNER_SLOTS.length;
    }

    private String title(String path, int page, int pages) {
        return plugin.texte(path).replace("%page%", String.valueOf(page)).replace("%max_page%", String.valueOf(pages));
    }

    /** Flèches des menus à plusieurs pages. */
    private void navigation(Menu menu, int page, int pages, int nextSlot, IntConsumer open) {
        if (page > 1) {
            menu.button(menu.inventory.getSize() - 9, item(Material.ARROW, plugin.texte("gui.previous_page"), List.of()),
                allowed(p -> open.accept(page - 1), "navigation", "blacklist"));
        }
        if (page < pages) {
            menu.button(nextSlot, item(Material.ARROW, plugin.texte("gui.next_page"), List.of()),
                allowed(p -> open.accept(page + 1), "navigation", "blacklist"));
        }
    }

    /** Description avec le joueur, le temps restant et l'annonce de ce slot. */
    private List<String> lore(String path, PlaceholderHandler.SlotData data) {
        List<String> lore = new ArrayList<>();
        for (String line : plugin.textes(path)) {
            lore.add(line.replace("%player%", data.getPlayerName()).replace("%time%", formatTime(data.getRemainingTime()))
                .replace("%message%", String.join(" ", data.getMessageLines())));
        }
        return lore;
    }

    private static ItemStack head(UUID uuid, String playerName, String name, List<String> lore) {
        return named(PlayerHeads.create(uuid, playerName), name, lore);
    }

    /** Objet dont le nom et la description sont les clés name et lore de cette section de messages.yml. */
    private ItemStack createItem(Material material, String path) {
        return item(material, plugin.texte(path + ".name"), plugin.textes(path + ".lore"));
    }

    private static ItemStack item(Material material, String name, List<String> lore) {
        return named(new ItemStack(material), name, lore);
    }

    private static ItemStack named(ItemStack item, String name, List<String> lore) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (!lore.isEmpty()) meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void fillBorders(Inventory inv) {
        ItemStack glass = item(Material.BLACK_STAINED_GLASS_PANE, "§r", List.of());
        int size = inv.getSize();
        for (int i = 0; i < 9; i++) inv.setItem(i, glass);
        for (int i = size - 9; i < size; i++) inv.setItem(i, glass);
        if (size > 27) {
            for (int i = 9; i < size - 9; i += 9) {
                inv.setItem(i, glass);
                inv.setItem(i + 8, glass);
            }
        }
    }

    private static String formatTime(long timeInMillis) {
        long hours = timeInMillis / 3600000;
        long minutes = (timeInMillis % 3600000) / 60000;
        long seconds = (timeInMillis % 60000) / 1000;
        return String.format("%02dh %02dm %02ds", hours, minutes, seconds);
    }
}
