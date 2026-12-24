package org.Cry_Legende.sHSlots;

import org.bukkit.scheduler.BukkitRunnable;

/** Un joueur dont le client est trop ancien pour la fenêtre : son prochain message du chat devient l'annonce de ce slot. */
public class CommandData {
    private final int slot;
    private BukkitRunnable countdownTask;

    public CommandData(int slot) {
        this.slot = slot;
    }

    public int getSlot() {
        return slot;
    }

    public void setCountdownTask(BukkitRunnable task) {
        this.countdownTask = task;
    }

    public void cancelCountdown() {
        if (this.countdownTask != null && !this.countdownTask.isCancelled()) {
            this.countdownTask.cancel();
        }
    }
}
