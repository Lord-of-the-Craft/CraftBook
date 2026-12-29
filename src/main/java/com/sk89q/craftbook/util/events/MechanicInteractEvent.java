package com.sk89q.craftbook.util.events;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Called after a player has used, or failed to use, a mechanic. It is meant for logging, so it can't be cancelled.
 *
 * <p>
 * It isn't called for redstone or self-triggered ICs, and it never contains the key of a hidden switch.
 * </p>
 */
public class MechanicInteractEvent extends PlayerEvent {

    public enum Result {
        TOGGLED("Toggled"),
        /** A hidden switch was opened by someone who holds its key. */
        OPENED_WITH_KEY("Opened with key"),
        /** Another plugin let the player skip the key check of a hidden switch, for example after lockpicking. */
        OPENED_WITHOUT_KEY("Opened without key"),
        WRONG_KEY("Wrong key"),
        /** The hidden switch has a key that can't be read, so nothing opens it. */
        KEY_LOST("Key lost"),
        WRONG_GROUP("Wrong group"),
        KEY_SET("Key set"),
        KEY_REMOVED("Key removed"),
        RESTOCKED("Restocked"),
        NO_PERMISSION("No permission"),
        /** The region, or another plugin, doesn't let the player use the block. */
        PROTECTED("Protected"),
        /** The mechanic isn't set up correctly, or it has run out of blocks. */
        FAILED("Failed"),
        CLICKED("Clicked"),
        CREATED("Created"),
        CREATE_DENIED("Creation denied"),
        /** The player may create it, but the sign isn't valid. */
        CREATE_FAILED("Creation failed"),
        BROKEN("Broken");

        private final String description;

        Result(String description) {

            this.description = description;
        }

        /**
         * Gets a short text for logs, such as <code>Wrong key</code>.
         *
         * @return The description
         */
        public String getDescription() {

            return description;
        }
    }

    private static final HandlerList handlers = new HandlerList();

    private final Block block;
    private final String mechanic;
    private final Result result;

    public MechanicInteractEvent(Player player, Block block, String mechanic, Result result) {

        super(player);
        this.block = block;
        this.mechanic = mechanic;
        this.result = result;
    }

    /**
     * Creates the event and calls it.
     */
    public static void call(Player player, Block block, String mechanic, Result result) {

        Bukkit.getPluginManager().callEvent(new MechanicInteractEvent(player, block, mechanic, result));
    }

    /**
     * Gets the block that was used. That is the sign, except for presses of a hidden switch, where it is the block in
     * front of the sign.
     *
     * @return The block
     */
    public Block getBlock() {

        return block;
    }

    /**
     * Gets the name of the mechanic, such as <code>HIDDEN_SWITCH</code>, <code>GATE</code> or <code>IC MC1200</code>.
     *
     * @return The name
     */
    public String getMechanic() {

        return mechanic;
    }

    public Result getResult() {

        return result;
    }

    @Override
    public HandlerList getHandlers() {

        return handlers;
    }

    public static HandlerList getHandlerList() {

        return handlers;
    }
}
