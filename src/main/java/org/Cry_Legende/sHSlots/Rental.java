package org.Cry_Legende.sHSlots;

import net.milkbowl.vault.economy.Economy;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.logging.Logger;

/**
 * Prix d'un slot réservé par /shslots rent (section rental de config.yml) : de l'argent, par Vault, et un objet du jeu. Les
 * deux sont pris ensemble, ou aucun.
 *
 * @param item null quand aucun objet n'est demandé
 */
record Rental(double money, Material item, int amount) {

    /** Ce qui empêche de payer. */
    enum Refusal { MONEY, ITEM, NO_ECONOMY }

    static Rental read(ConfigurationSection config, Logger log) {
        double money = Math.max(0, config.getDouble("rental.money"));
        int amount = Math.max(0, config.getInt("rental.amount"));
        Material item = amount == 0 ? null : NomsJeu.materiau(config.getString("rental.item"), log, "config.yml rental.item");
        return new Rental(money, item, amount);
    }

    /**
     * Prend le prix au joueur. Appelé sur le fil principal : rien ne change entre la vérification et le paiement. Seul un
     * objet simple compte, jamais un objet renommé ou marqué par un autre plugin.
     *
     * @return null si tout est payé, sinon la raison du refus et rien n'est pris
     */
    Refusal pay(Player player) {
        boolean bank = money > 0;
        if (bank && !(Bukkit.getPluginManager().isPluginEnabled("Vault") && Bank.ready())) return Refusal.NO_ECONOMY;
        if (bank && !Bank.has(player, money)) return Refusal.MONEY;
        if (item != null && !player.getInventory().containsAtLeast(ItemStack.of(item), amount)) return Refusal.ITEM;
        if (bank && !Bank.take(player, money)) return Refusal.MONEY;
        if (item != null) player.getInventory().removeItem(ItemStack.of(item, amount));
        return null;
    }

    /** Les appels à Vault, dans une classe chargée seulement s'il est installé. */
    private static final class Bank {

        private static Economy economy() {
            RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
            return provider == null ? null : provider.getProvider();
        }

        static boolean ready() {
            return economy() != null;
        }

        static boolean has(Player player, double money) {
            return economy().has(player, money);
        }

        static boolean take(Player player, double money) {
            return economy().withdrawPlayer(player, money).transactionSuccess();
        }
    }
}
