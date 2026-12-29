package com.sk89q.craftbook.mechanics;

import com.google.common.hash.Hasher;
import com.google.common.hash.Hashing;
import com.sk89q.craftbook.util.ItemUtil;
import org.bukkit.ChatColor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * The parts of an item that matter when it is used as the key of a {@link HiddenSwitch}.
 *
 * <p>
 * Unlike {@link ItemUtil#areItemsIdentical}, the comparison has a direction. <code>$IGNORE</code> is a wildcard in the
 * key only, and an unnamed held item never matches a named key. Otherwise a player could open a switch without the key,
 * by holding an unnamed item or one they renamed to <code>$IGNORE</code>.
 * </p>
 *
 * @param type The item type, such as <code>minecraft:tripwire_hook</code>
 * @param name The display name, or null if the item has none
 * @param lore The lore lines, empty if the item has none
 * @param enchants Enchantment levels by enchantment id
 * @param storedEnchants Levels of the enchantments stored in an enchanted book
 * @param book A hash of a book's author, title and pages, or null if there are none
 */
public record HiddenSwitchKey(String type, String name, List<String> lore, Map<String, Integer> enchants,
        Map<String, Integer> storedEnchants, String book) {

    /** How much of the held item has to match the key. */
    public enum Match {
        /** Only the item type. */
        ITEM,
        /** The item type and the name. */
        NAME,
        /** Everything in the key. */
        META;

        /**
         * Reads a config value.
         *
         * @param text The value, in any case
         * @return The mode, or null if there is none with that name
         */
        static Match parse(String text) {

            for (Match match : values())
                if (match.name().equals(text.trim().toUpperCase(Locale.ENGLISH))) return match;
            return null;
        }
    }

    private static final String WILDCARD = "$IGNORE";

    /** Different on every start, so that a key can't be guessed from its fingerprint. */
    private static final String FINGERPRINT_SALT = Long.toHexString(new SecureRandom().nextLong());

    public HiddenSwitchKey {
        Objects.requireNonNull(type);
        lore = List.copyOf(lore);
        enchants = Map.copyOf(enchants);
        storedEnchants = Map.copyOf(storedEnchants);
    }

    /**
     * Reads the key details of an item.
     *
     * @param item The item
     * @return The key, or null if there is no item
     */
    public static HiddenSwitchKey of(ItemStack item) {

        if (!ItemUtil.isStackValid(item)) return null;

        String type = item.getType().getKey().toString();
        ItemMeta meta = item.hasItemMeta() ? item.getItemMeta() : null;
        if (meta == null) return new HiddenSwitchKey(type, null, List.of(), Map.of(), Map.of(), null);

        String name = meta.hasDisplayName() ? normalise(meta.getDisplayName()) : "";

        List<String> lore = new ArrayList<>();
        if (meta.hasLore())
            for (String line : meta.getLore())
                lore.add(normalise(line));

        return new HiddenSwitchKey(type, name.isEmpty() ? null : name, lore, levels(meta.getEnchants()),
                meta instanceof EnchantmentStorageMeta stored ? levels(stored.getStoredEnchants()) : Map.of(),
                meta instanceof BookMeta bookMeta ? hash(bookMeta) : null);
    }

    /**
     * Checks whether a held item opens this key.
     *
     * @param held The held item, may be null or air
     * @param match How much of the item has to match
     * @return If it opens this key
     */
    public boolean matches(ItemStack held, Match match) {

        return matches(of(held), match);
    }

    boolean matches(HiddenSwitchKey held, Match match) {

        if (held == null || !type.equals(held.type)) return false;
        if (match == Match.ITEM) return true;

        // A key made only of wildcards has always accepted the plain item.
        if (isOnlyWildcards() && held.isPlain()) return true;

        if (name == null ? held.name != null : !name.equals(WILDCARD) && !name.equals(held.name)) return false;
        if (match == Match.NAME) return true;

        if (lore.size() != held.lore.size()) return false;
        for (int i = 0; i < lore.size(); i++)
            if (!lore.get(i).contains(WILDCARD) && !lore.get(i).equals(held.lore.get(i))) return false;

        return enchants.equals(held.enchants) && storedEnchants.equals(held.storedEnchants)
                && (book == null ? held.book == null : book.equals(held.book));
    }

    /**
     * Checks whether this can be set as a key by right clicking a sign with the item. It needs a name, unless names
     * aren't checked. It can't contain the wildcard, which would turn a real item into a key that other items open.
     *
     * @param match How much of an item has to match the key
     * @return If it can be bound to a sign
     */
    public boolean isBindable(Match match) {

        return (name == null ? match == Match.ITEM : !name.contains(WILDCARD))
                && lore.stream().noneMatch(line -> line.contains(WILDCARD));
    }

    /**
     * Identifies this key without revealing it. It is different after every restart.
     *
     * @return The fingerprint
     */
    String fingerprint() {

        List<String> parts = new ArrayList<>(List.of(FINGERPRINT_SALT, type, name == null ? "" : name,
                book == null ? "" : book, new TreeMap<>(enchants).toString(), new TreeMap<>(storedEnchants).toString()));
        parts.addAll(lore);
        return hash(parts);
    }

    private boolean isOnlyWildcards() {

        return (name == null || name.equals(WILDCARD)) && lore.stream().allMatch(WILDCARD::equals)
                && enchants.isEmpty() && storedEnchants.isEmpty() && book == null;
    }

    private boolean isPlain() {

        return name == null && lore.isEmpty() && enchants.isEmpty() && storedEnchants.isEmpty() && book == null;
    }

    private static String normalise(String text) {

        return ChatColor.translateAlternateColorCodes('&', ItemUtil.stripResetChar(text.trim()));
    }

    private static Map<String, Integer> levels(Map<Enchantment, Integer> enchants) {

        Map<String, Integer> levels = new TreeMap<>();
        enchants.forEach((enchant, level) -> levels.put(enchant.getKey().toString(), level));
        return levels;
    }

    private static String hash(BookMeta book) {

        if (!book.hasAuthor() && !book.hasTitle() && !book.hasPages()) return null;

        List<String> parts = new ArrayList<>();
        parts.add(book.hasAuthor() ? book.getAuthor() : "");
        parts.add(book.hasTitle() ? book.getTitle() : "");
        if (book.hasPages()) parts.addAll(book.getPages());
        return hash(parts);
    }

    private static String hash(List<String> parts) {

        Hasher hasher = Hashing.sha256().newHasher();
        for (String part : parts)
            hasher.putInt(part.length()).putString(part, StandardCharsets.UTF_8);
        return hasher.hash().toString();
    }

    /**
     * Leaves the details out, so that a key can't end up in a log by accident.
     */
    @Override
    public String toString() {

        return "HiddenSwitchKey[hidden]";
    }
}
