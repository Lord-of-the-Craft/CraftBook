package com.sk89q.craftbook.mechanics;

import com.sk89q.craftbook.mechanics.HiddenSwitchKey.Match;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HiddenSwitchKeyTest {

    private static final HiddenSwitchKey PLAIN = key(null);
    private static final HiddenSwitchKey CELLAR = key("Cellar Key");

    private static HiddenSwitchKey key(String name, String... lore) {

        return new HiddenSwitchKey("minecraft:tripwire_hook", name, List.of(lore), Map.of(), Map.of(), null);
    }

    @Test
    public void matchesTheSameKey() {

        assertTrue(CELLAR.matches(key("Cellar Key"), Match.META));
        assertTrue(key("Cellar Key", "Rusty").matches(key("Cellar Key", "Rusty"), Match.META));
        assertTrue(PLAIN.matches(PLAIN, Match.META));
    }

    @Test
    public void rejectsDifferentItems() {

        assertFalse(CELLAR.matches(key("Attic Key"), Match.META));
        assertFalse(CELLAR.matches(key("Cellar Key", "Rusty"), Match.META));
        assertFalse(key("Cellar Key", "Rusty").matches(CELLAR, Match.META));
        assertFalse(PLAIN.matches(CELLAR, Match.META));
        assertFalse(CELLAR.matches((HiddenSwitchKey) null, Match.META));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:stick", "Cellar Key", List.of(), Map.of(), Map.of(), null), Match.META));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:tripwire_hook", "Cellar Key", List.of(), Map.of("minecraft:unbreaking", 1), Map.of(), null), Match.META));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:tripwire_hook", "Cellar Key", List.of(), Map.of(), Map.of(), "hash"), Match.META));
    }

    @Test
    public void unnamedItemDoesNotOpenNamedKey() {

        assertFalse(CELLAR.matches(PLAIN, Match.META));
    }

    @Test
    public void wildcardOnlyWorksInTheKey() {

        assertFalse(CELLAR.matches(key("$IGNORE"), Match.META));
        assertFalse(key("Cellar Key", "Rusty").matches(key("Cellar Key", "$IGNORE"), Match.META));

        assertTrue(key("$IGNORE").matches(CELLAR, Match.META));
        assertTrue(key("$IGNORE").matches(PLAIN, Match.META));
        assertTrue(key("$IGNORE", "Rusty").matches(key("Anything", "Rusty"), Match.META));
        assertFalse(key("$IGNORE", "Rusty").matches(key("Anything", "Shiny"), Match.META));
        assertTrue(key("Cellar Key", "$IGNORE").matches(key("Cellar Key", "Rusty"), Match.META));
        assertTrue(key("$IGNORE", "$IGNORE").matches(PLAIN, Match.META));
    }

    @Test
    public void onlyNamedKeysWithoutWildcardsAreBindable() {

        assertTrue(CELLAR.isBindable(Match.META));
        assertFalse(PLAIN.isBindable(Match.META));
        assertFalse(key("$IGNORE").isBindable(Match.META));
        assertFalse(key("Cellar Key", "$IGNORE").isBindable(Match.META));
    }

    @Test
    public void fingerprintFollowsTheKeyAndHidesIt() {

        assertEquals(CELLAR.fingerprint(), key("Cellar Key").fingerprint());
        assertFalse(CELLAR.fingerprint().equals(PLAIN.fingerprint()));
        assertFalse(CELLAR.fingerprint().equals(key("Cellar Key", "Rusty").fingerprint()));
        assertFalse(key("Cellar Key", "a", "b").fingerprint().equals(key("Cellar Key", "ab").fingerprint()));
        assertFalse(CELLAR.fingerprint().contains("Cellar"));
    }

    @Test
    public void toStringHidesTheKey() {

        assertFalse(CELLAR.toString().contains("Cellar"));
    }

    @Test
    public void itemMatchChecksOnlyTheType() {

        HiddenSwitchKey enchanted = new HiddenSwitchKey("minecraft:tripwire_hook", null, List.of("Rusty"), Map.of("minecraft:unbreaking", 1), Map.of(), "hash");
        for (HiddenSwitchKey held : List.of(PLAIN, CELLAR, key("Attic Key", "Shiny"), enchanted)) {
            assertTrue(CELLAR.matches(held, Match.ITEM));
            assertTrue(PLAIN.matches(held, Match.ITEM));
            assertTrue(enchanted.matches(held, Match.ITEM));
        }
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:stick", "Cellar Key", List.of(), Map.of(), Map.of(), null), Match.ITEM));
        assertFalse(CELLAR.matches((HiddenSwitchKey) null, Match.ITEM));
    }

    @Test
    public void nameMatchChecksTypeAndName() {

        assertTrue(CELLAR.matches(key("Cellar Key", "Rusty"), Match.NAME));
        assertTrue(key("Cellar Key", "Rusty").matches(CELLAR, Match.NAME));
        assertTrue(CELLAR.matches(new HiddenSwitchKey("minecraft:tripwire_hook", "Cellar Key", List.of(), Map.of("minecraft:unbreaking", 1), Map.of(), "hash"), Match.NAME));
        assertTrue(key("$IGNORE").matches(key("Anything", "Rusty"), Match.NAME));

        assertFalse(CELLAR.matches(key("Attic Key"), Match.NAME));
        assertFalse(CELLAR.matches(PLAIN, Match.NAME));
        assertFalse(CELLAR.matches(key("$IGNORE"), Match.NAME));
        assertFalse(PLAIN.matches(CELLAR, Match.NAME));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:stick", "Cellar Key", List.of(), Map.of(), Map.of(), null), Match.NAME));
    }

    @Test
    public void unnamedKeysAreOnlyBindableWhenNamesAreNotChecked() {

        assertTrue(PLAIN.isBindable(Match.ITEM));
        assertTrue(CELLAR.isBindable(Match.ITEM));
        assertFalse(key("$IGNORE").isBindable(Match.ITEM));
        assertFalse(PLAIN.isBindable(Match.NAME));
    }

    @Test
    public void readsTheConfigValue() {

        assertEquals(Match.ITEM, Match.parse("Item"));
        assertEquals(Match.NAME, Match.parse(" name "));
        assertEquals(Match.META, Match.parse("META"));
        assertEquals(null, Match.parse("lore"));
    }
}
