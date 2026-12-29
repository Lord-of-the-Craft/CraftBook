package com.sk89q.craftbook.mechanics;

import com.sk89q.craftbook.ChangedSign;
import com.sk89q.craftbook.bukkit.CraftBookPlugin;
import com.sk89q.craftbook.util.ItemSyntax;
import com.sk89q.craftbook.util.ParsingUtil;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Sign;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Whether a {@link HiddenSwitch} sign needs a key, and which one.
 *
 * <p>
 * New keys are stored in the sign's persistent data, which isn't sent to players, and line 1 only shows
 * {@link #MARKER}. Signs made before that have the key written on line 1, and still work.
 * </p>
 *
 * @param state Whether there is a key
 * @param key The key, or null unless the state is {@link State#KEYED}
 */
public record HiddenSwitchLock(State state, HiddenSwitchKey key) {

    public enum State {
        /** No key is needed. */
        OPEN,
        /** A key is needed. */
        KEYED,
        /** There should be a key, but it can't be read. Nothing opens the switch until a new key is set. */
        KEY_LOST
    }

    /** Shown on line 1 of a sign with a stored key. */
    public static final String MARKER = "[Hidden Key]";

    private static final HiddenSwitchLock OPEN = new HiddenSwitchLock(State.OPEN, null);
    private static final HiddenSwitchLock KEY_LOST = new HiddenSwitchLock(State.KEY_LOST, null);

    /**
     * Reads the lock of a sign. The stored key is used if there is one, whatever line 1 says.
     *
     * @param sign The sign
     * @return The lock
     */
    public static HiddenSwitchLock read(ChangedSign sign) {

        PersistentDataContainer data = sign.getSign().getPersistentDataContainer();
        if (hasStoredKey(sign.getSign())) return readStored(data);

        if (isMarker(sign.getRawLine(0))) return KEY_LOST;

        return parse(sign.getRawLine(0));
    }

    /**
     * Checks whether a sign has a stored key, even one that can't be read.
     *
     * @param sign The sign
     * @return If it has a stored key
     */
    public static boolean hasStoredKey(Sign sign) {

        return sign.getPersistentDataContainer().getKeys().contains(id("hidden_switch_key"));
    }

    /**
     * Checks whether a held item opens this lock.
     *
     * @param held The held item, may be null or air
     * @param match How much of the item has to match the key
     * @return If the switch can be used while holding it
     */
    public boolean isOpenedBy(ItemStack held, HiddenSwitchKey.Match match) {

        return switch (state) {
            case OPEN -> true;
            case KEYED -> key.matches(held, match);
            case KEY_LOST -> false;
        };
    }

    /**
     * Checks whether line 1 of a sign is the marker for a stored key.
     *
     * @param line The line
     * @return If it is the marker
     */
    public static boolean isMarker(String line) {

        return line != null && ChatColor.stripColor(line).trim().equalsIgnoreCase(MARKER);
    }

    /**
     * Stores a key written in {@link ItemSyntax}. The caller sets line 1 to {@link #MARKER} and updates the sign.
     *
     * @param sign The sign
     * @param text The text, as it was typed on line 1
     */
    public static void store(Sign sign, String text) {

        PersistentDataContainer data = sign.getPersistentDataContainer();
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(id("text"), PersistentDataType.STRING, text);
        data.set(id("hidden_switch_key"), PersistentDataType.TAG_CONTAINER, stored);
    }

    /**
     * Stores a key taken from an item. The caller sets line 1 to {@link #MARKER} and updates the sign.
     *
     * @param sign The sign
     * @param key The key
     */
    public static void store(Sign sign, HiddenSwitchKey key) {

        PersistentDataContainer data = sign.getPersistentDataContainer();
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(id("type"), PersistentDataType.STRING, key.type());
        if (key.name() != null) stored.set(id("name"), PersistentDataType.STRING, key.name());
        stored.set(id("lore"), PersistentDataType.LIST.strings(), key.lore());
        stored.set(id("enchants"), PersistentDataType.LIST.strings(), joinLevels(key.enchants()));
        stored.set(id("stored_enchants"), PersistentDataType.LIST.strings(), joinLevels(key.storedEnchants()));
        if (key.book() != null) stored.set(id("book"), PersistentDataType.STRING, key.book());
        data.set(id("hidden_switch_key"), PersistentDataType.TAG_CONTAINER, stored);
    }

    /**
     * Removes the stored key, if there is one. The caller updates the sign.
     *
     * @param sign The sign
     */
    public static void clear(Sign sign) {

        sign.getPersistentDataContainer().remove(id("hidden_switch_key"));
    }

    private static HiddenSwitchLock readStored(PersistentDataContainer data) {

        try {
            PersistentDataContainer stored = data.get(id("hidden_switch_key"), PersistentDataType.TAG_CONTAINER);

            String text = stored.get(id("text"), PersistentDataType.STRING);
            if (text != null) {
                HiddenSwitchLock lock = parse(text);
                // A key was set here, so never treat it as an unlocked switch.
                return lock.state == State.OPEN ? KEY_LOST : lock;
            }

            return new HiddenSwitchLock(State.KEYED, new HiddenSwitchKey(
                    stored.get(id("type"), PersistentDataType.STRING),
                    stored.get(id("name"), PersistentDataType.STRING),
                    stored.get(id("lore"), PersistentDataType.LIST.strings()),
                    splitLevels(stored.get(id("enchants"), PersistentDataType.LIST.strings())),
                    splitLevels(stored.get(id("stored_enchants"), PersistentDataType.LIST.strings())),
                    stored.get(id("book"), PersistentDataType.STRING)));
        } catch (RuntimeException e) {
            // Damaged data. The exception may contain the key, so it isn't logged.
            return KEY_LOST;
        }
    }

    /**
     * Reads a key written in {@link ItemSyntax}.
     *
     * @param text The text of line 1
     * @return The lock
     */
    static HiddenSwitchLock parse(String text) {

        try {
            HiddenSwitchKey key = HiddenSwitchKey.of(ItemSyntax.getItem(ParsingUtil.parseLine(text, null).trim()));
            return key == null ? OPEN : new HiddenSwitchLock(State.KEYED, key);
        } catch (RuntimeException e) {
            return KEY_LOST;
        }
    }

    private static List<String> joinLevels(Map<String, Integer> levels) {

        List<String> joined = new ArrayList<>();
        levels.forEach((enchant, level) -> joined.add(enchant + '=' + level));
        return joined;
    }

    private static Map<String, Integer> splitLevels(List<String> joined) {

        Map<String, Integer> levels = new HashMap<>();
        for (String entry : joined) {
            int split = entry.lastIndexOf('=');
            levels.put(entry.substring(0, split), Integer.parseInt(entry.substring(split + 1)));
        }
        return levels;
    }

    private static NamespacedKey id(String name) {

        return new NamespacedKey(CraftBookPlugin.inst(), name);
    }
}
