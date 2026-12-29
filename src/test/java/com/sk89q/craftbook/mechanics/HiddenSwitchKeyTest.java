package com.sk89q.craftbook.mechanics;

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

        assertTrue(CELLAR.matches(key("Cellar Key")));
        assertTrue(key("Cellar Key", "Rusty").matches(key("Cellar Key", "Rusty")));
        assertTrue(PLAIN.matches(PLAIN));
    }

    @Test
    public void rejectsDifferentItems() {

        assertFalse(CELLAR.matches(key("Attic Key")));
        assertFalse(CELLAR.matches(key("Cellar Key", "Rusty")));
        assertFalse(key("Cellar Key", "Rusty").matches(CELLAR));
        assertFalse(PLAIN.matches(CELLAR));
        assertFalse(CELLAR.matches((HiddenSwitchKey) null));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:stick", "Cellar Key", List.of(), Map.of(), Map.of(), null)));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:tripwire_hook", "Cellar Key", List.of(), Map.of("minecraft:unbreaking", 1), Map.of(), null)));
        assertFalse(CELLAR.matches(new HiddenSwitchKey("minecraft:tripwire_hook", "Cellar Key", List.of(), Map.of(), Map.of(), "hash")));
    }

    @Test
    public void unnamedItemDoesNotOpenNamedKey() {

        assertFalse(CELLAR.matches(PLAIN));
    }

    @Test
    public void wildcardOnlyWorksInTheKey() {

        assertFalse(CELLAR.matches(key("$IGNORE")));
        assertFalse(key("Cellar Key", "Rusty").matches(key("Cellar Key", "$IGNORE")));

        assertTrue(key("$IGNORE").matches(CELLAR));
        assertTrue(key("$IGNORE").matches(PLAIN));
        assertTrue(key("$IGNORE", "Rusty").matches(key("Anything", "Rusty")));
        assertFalse(key("$IGNORE", "Rusty").matches(key("Anything", "Shiny")));
        assertTrue(key("Cellar Key", "$IGNORE").matches(key("Cellar Key", "Rusty")));
        assertTrue(key("$IGNORE", "$IGNORE").matches(PLAIN));
    }

    @Test
    public void onlyNamedKeysWithoutWildcardsAreBindable() {

        assertTrue(CELLAR.isBindable());
        assertFalse(PLAIN.isBindable());
        assertFalse(key("$IGNORE").isBindable());
        assertFalse(key("Cellar Key", "$IGNORE").isBindable());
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
}
