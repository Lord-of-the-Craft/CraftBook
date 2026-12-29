package com.sk89q.craftbook.mechanics;

import com.sk89q.craftbook.bukkit.CraftBookPlugin;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;

/**
 * The sign of a {@link HiddenSwitch}, as other plugins see it. Get one from {@link HiddenSwitch#find}.
 *
 * <p>
 * This is a snapshot, so look it up again instead of keeping it. It never gives out the key itself.
 * </p>
 */
public final class HiddenSwitchSign {

    private final Block block;
    private final HiddenSwitchLock lock;
    private final String group;
    private final HiddenSwitchKey.Match keyMatch;

    HiddenSwitchSign(Block block, HiddenSwitchLock lock, String group, HiddenSwitchKey.Match keyMatch) {

        this.block = block;
        this.lock = lock;
        this.group = group;
        this.keyMatch = keyMatch;
    }

    /**
     * Gets the block of the sign, which is behind the block that players press.
     *
     * @return The sign block
     */
    public Block getBlock() {

        return block;
    }

    /**
     * Checks whether the switch is locked. That includes a sign whose key was lost, which no item opens.
     *
     * @return If a key is needed
     */
    public boolean isLocked() {

        return lock.state() != HiddenSwitchLock.State.OPEN;
    }

    /**
     * Checks whether the player holds an item that opens the switch, in either hand. Always true if it isn't locked.
     *
     * @param player The player
     * @return If the key check passes
     */
    public boolean isOpenedBy(Player player) {

        PlayerInventory inventory = player.getInventory();
        return lock.isOpenedBy(inventory.getItemInMainHand(), keyMatch)
                || lock.isOpenedBy(inventory.getItemInOffHand(), keyMatch);
    }

    /**
     * Checks whether the player may use the switch, apart from the key: the permission to use hidden switches, and the
     * group on line 3. Region protection isn't checked.
     *
     * @param player The player
     * @return If the player may use it
     */
    public boolean isAllowed(Player player) {

        return player.hasPermission("craftbook.mech.hiddenswitch.use") && isInGroup(player);
    }

    boolean isInGroup(Player player) {

        return group.isEmpty() || CraftBookPlugin.inst().inGroup(player, group);
    }

    /**
     * Identifies the current key without revealing it, to notice when the key is changed. It is different after every
     * restart, so don't save it.
     *
     * @return The fingerprint, or an empty string if there is no readable key
     */
    public String getKeyFingerprint() {

        return lock.state() == HiddenSwitchLock.State.KEYED ? lock.key().fingerprint() : "";
    }

    HiddenSwitchLock lock() {

        return lock;
    }
}
