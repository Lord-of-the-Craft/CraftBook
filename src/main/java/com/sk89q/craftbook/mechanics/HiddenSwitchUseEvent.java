package com.sk89q.craftbook.mechanics;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Called when a player presses the block of a {@link HiddenSwitch}, before their key is checked. They have already
 * passed the permission, region protection and group checks.
 *
 * <p>
 * Cancelling it stops the press without a message.
 * </p>
 */
public class HiddenSwitchUseEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList handlers = new HandlerList();

    private final Block clickedBlock;
    private final HiddenSwitchSign sign;
    private boolean keyBypassed;
    private boolean cancelled;

    public HiddenSwitchUseEvent(Player player, Block clickedBlock, HiddenSwitchSign sign) {

        super(player);
        this.clickedBlock = clickedBlock;
        this.sign = sign;
    }

    /**
     * Gets the block that the player pressed.
     *
     * @return The block
     */
    public Block getClickedBlock() {

        return clickedBlock;
    }

    /**
     * Gets the sign of the switch.
     *
     * @return The sign
     */
    public HiddenSwitchSign getSign() {

        return sign;
    }

    /**
     * Checks whether the switch works without its key this time.
     *
     * @return If the key check is skipped
     */
    public boolean isKeyBypassed() {

        return keyBypassed;
    }

    /**
     * Lets the switch work without its key, for this press only.
     *
     * @param keyBypassed Whether to skip the key check
     */
    public void setKeyBypassed(boolean keyBypassed) {

        this.keyBypassed = keyBypassed;
    }

    @Override
    public boolean isCancelled() {

        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {

        this.cancelled = cancelled;
    }

    @Override
    public HandlerList getHandlers() {

        return handlers;
    }

    public static HandlerList getHandlerList() {

        return handlers;
    }
}
