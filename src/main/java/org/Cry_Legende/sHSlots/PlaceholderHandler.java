package org.Cry_Legende.sHSlots;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PlaceholderHandler extends PlaceholderExpansion {
    private final SHSlots plugin;
    // PlaceholderAPI peut être interrogé hors du thread principal
    private final Map<Integer, SlotData> slotDataMap = new ConcurrentHashMap<>();

    public PlaceholderHandler(SHSlots plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public boolean canRegister() {
        return true;
    }

    @Override
    public String getAuthor() {
        return plugin.getPluginMeta().getAuthors().toString();
    }

    @Override
    public String getIdentifier() {
        return "shslots";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public String onPlaceholderRequest(Player player, String identifier) {
        // %shslots_blacklisted% : le joueur qui demande est interdit de slots (menu de réservation : pas de paiement refusé après coup)
        if (identifier.equals("blacklisted")) {
            return player != null && plugin.isBlacklisted(player.getName()) ? "true" : "false";
        }
        // « <slot>_<type> » : lu sans découper la chaîne ni créer d'objet, PlaceholderAPI est interrogé à chaque rafraîchissement des menus
        int separator = identifier.indexOf('_');
        if (separator <= 0) return null;
        int slot;
        try {
            slot = Integer.parseInt(identifier, 0, separator, 10);
        } catch (NumberFormatException e) {
            return null;
        }
        int end = identifier.indexOf('_', separator + 1);
        String type = end < 0 ? identifier.substring(separator + 1) : identifier.substring(separator + 1, end);
        if (type.isEmpty()) return null;

        SlotData data = slotDataMap.get(slot);
        long remaining = data == null ? 0 : data.getRemainingTime();
        if (remaining <= 0) {
            // le retrait se fait sur le fil principal (purgeExpired), qui compte les visites
            return getDefaultValueForPlaceholder();
        }

        switch (type) {
            case "player":
                return data.getPlayerName();
            case "message1":
                return data.getMessageLine(0);
            case "message2":
                return data.getMessageLine(1);
            case "message3":
                return data.getMessageLine(2);
            case "time":
                return String.valueOf(remaining / 1000);
            case "timeformatted":
                return formatTime(remaining);
            default:
                return null;
        }
    }

    public void setSlotData(int slot, String playerName, String message, long remainingTime) {
        String[] lines = splitMessageIntoLines(message);
        SlotData data = new SlotData(playerName, lines, message, System.currentTimeMillis(), remainingTime);
        SlotData before = slotDataMap.get(slot);
        if (before != null && before.playerName.equalsIgnoreCase(playerName)) {
            data.visitors.addAll(before.visitors);
        }
        slotDataMap.put(slot, data);
    }

    /** L'annonce de ce joueur sur ce slot, vide s'il ne l'a pas : le même slot redonné la garde. */
    String messageOf(int slot, String playerName) {
        return isSlotOccupiedByPlayer(slot, playerName) ? slotDataMap.get(slot).getRawMessage() : "";
    }

    public void removeSlotData(int slot) {
        slotDataMap.remove(slot);
    }

    public void updateSlotMessage(int slot, String message) {
        SlotData currentData = slotDataMap.get(slot);
        if (currentData != null) {
            SlotData data = new SlotData(currentData.playerName, splitMessageIntoLines(message), message, currentData.startTime, currentData.duration);
            data.visitors.addAll(currentData.visitors);
            slotDataMap.put(slot, data);
        }
    }

    /** Appelé une fois pour chaque slot retiré parce que son temps est écoulé. */
    private java.util.function.Consumer<SlotData> ended = data -> { };

    void onEnd(java.util.function.Consumer<SlotData> ended) {
        this.ended = ended;
    }

    /** Retire les slots expirés (sinon un ancien slot bloque l'attribution d'un nouveau). Fil principal. */
    public void purgeExpired() {
        for (Map.Entry<Integer, SlotData> entry : slotDataMap.entrySet()) {
            if (entry.getValue().getRemainingTime() <= 0 && slotDataMap.remove(entry.getKey(), entry.getValue())) {
                ended.accept(entry.getValue());
            }
        }
    }

    private String[] splitMessageIntoLines(String message) {
        return splitMessageIntoLines(message, plugin.getLongueurLigne());
    }

    /** Coupe le message en trois lignes d'au plus {@code max} caractères, la couleur de la ligne précédente reprise en tête. */
    static String[] splitMessageIntoLines(String message, int max) {
        String[] words = message.split(" ");
        String[] lines = new String[]{"", "", ""};
        StringBuilder currentLine = new StringBuilder();

        for (String word : words) {
            // Gestion des mots très longs qui dépassent la longueur d'une ligne à eux seuls
            while (word.length() > max) {
                int spaceLeft = max - currentLine.length();
                if (spaceLeft > 0) {
                    currentLine.append(word.substring(0, spaceLeft));
                    word = word.substring(spaceLeft);
                }

                // CORRECTION : Persistance de la couleur lors de la coupe d'un mot long
                String lastColors = ChatColor.getLastColors(currentLine.toString());
                assignLine(lines, currentLine);
                currentLine.append(lastColors); // On applique la couleur au début de la nouvelle ligne

                if (spaceLeft <= 0) {
                    // Si la ligne était déjà pleine, on coupe brutalement le mot
                    if (currentLine.length() + max <= currentLine.capacity()) { // Check basique
                        // Logique originale conservée ici pour la structure,
                        // mais le mot est réduit par la boucle while
                        currentLine.append(word.substring(0, max));
                        word = word.substring(max);
                    } else {
                        // Fallback safe si la logique précédente échoue
                        String chunk = word.substring(0, Math.min(word.length(), max));
                        currentLine.append(chunk);
                        word = word.substring(chunk.length());
                    }
                }
            }

            if (currentLine.length() + word.length() <= max) {
                currentLine.append(word);
                if (word.length() < max) currentLine.append(" ");
            } else {
                // CORRECTION : Persistance de la couleur pour le saut de ligne standard
                String lastColors = ChatColor.getLastColors(currentLine.toString());

                assignLine(lines, currentLine);

                // On commence la nouvelle ligne avec les couleurs de la précédente + le mot
                currentLine.append(lastColors).append(word).append(" ");
            }
        }

        assignLine(lines, currentLine);
        return lines;
    }

    private static void assignLine(String[] lines, StringBuilder currentLine) {
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].isEmpty()) {
                lines[i] = currentLine.toString().trim();
                currentLine.setLength(0);
                break;
            }
        }
    }

    String formatTime(long timeInMillis) {
        long hours = timeInMillis / 3600000;
        long minutes = (timeInMillis % 3600000) / 60000;
        long seconds = (timeInMillis % 60000) / 1000;
        StringBuilder text = new StringBuilder(8);
        if (hours < 10) text.append('0');
        text.append(hours).append(':');
        if (minutes < 10) text.append('0');
        text.append(minutes).append(':');
        if (seconds < 10) text.append('0');
        return text.append(seconds).toString();
    }

    /** Le slot est à ce joueur et n'a pas expiré (un slot expiré ne retient plus son message ni ne le fait taire dans le chat). */
    public boolean isSlotOccupiedByPlayer(int slot, String playerName) {
        SlotData data = slotDataMap.get(slot);
        return data != null && data.getRemainingTime() > 0 && data.getPlayerName().equalsIgnoreCase(playerName);
    }

    private String getDefaultValueForPlaceholder() {
        return "none";
    }

    public boolean isSlotOccupied(int slot) {
        return slotDataMap.containsKey(slot) && (slotDataMap.get(slot).getRemainingTime() > 0);
    }

    public boolean isSlotOccupiedWithMessage(int slot) {
        SlotData data = slotDataMap.get(slot);
        return data != null && data.getRemainingTime() > 0 && !data.getMessageLine(0).isEmpty();
    }

    public Map<Integer, SlotData> getSlotDataMap() {
        return slotDataMap;
    }

    public boolean hasSlot(String playerName) {
        return slotDataMap.values().stream().anyMatch(data -> data.getPlayerName().equalsIgnoreCase(playerName));
    }

    public int getSlotByPlayerName(String playerName) {
        return slotDataMap.entrySet().stream()
            .filter(entry -> entry.getValue().getPlayerName().equalsIgnoreCase(playerName))
            .map(Map.Entry::getKey)
            .findFirst().orElse(-1);
    }

    public static class SlotData {
        private final String playerName;
        private final String[] messageLines;
        // Message tel que saisi : c'est lui qu'on enregistre. Les lignes sont déjà coupées et recolorées, les recouper à
        // chaque chargement ajoutait des codes couleur et rognait le texte à chaque redémarrage.
        private final String rawMessage;
        private final long startTime;
        private final long duration;
        /** Pseudos, en minuscules, de ceux qui sont venus par ce slot. */
        private final java.util.Set<String> visitors = ConcurrentHashMap.newKeySet();

        /** Note une visite, comptée une fois par joueur. */
        void visiter(String name) {
            visitors.add(name.toLowerCase(java.util.Locale.ROOT));
        }

        int visites() {
            return visitors.size();
        }

        java.util.Set<String> visiteurs() {
            return visitors;
        }

        public SlotData(String playerName, String[] messageLines, long startTime, long duration) {
            this(playerName, messageLines, String.join(" ", messageLines), startTime, duration);
        }

        public SlotData(String playerName, String[] messageLines, String rawMessage, long startTime, long duration) {
            this.playerName = playerName;
            this.messageLines = messageLines;
            this.rawMessage = rawMessage;
            this.startTime = startTime;
            this.duration = duration;
        }

        /** Message tel que le joueur l'a saisi (vide tant qu'il n'a rien écrit). */
        public String getRawMessage() {
            return rawMessage;
        }

        public String[] getMessageLines() {
            return messageLines;
        }

        public String getPlayerName() {
            return playerName;
        }

        public String getMessageLine(int index) {
            return index < messageLines.length ? messageLines[index] : "";
        }

        public long getRemainingTime() {
            long elapsed = System.currentTimeMillis() - this.startTime;
            return Math.max(0, this.duration - elapsed);
        }
    }
}
