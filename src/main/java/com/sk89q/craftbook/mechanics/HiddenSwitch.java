package com.sk89q.craftbook.mechanics;

import com.sk89q.craftbook.CraftBookPlayer;
import com.sk89q.craftbook.bukkit.util.CraftBookBukkitUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import com.sk89q.craftbook.AbstractCraftBookMechanic;
import com.sk89q.craftbook.ChangedSign;
import com.sk89q.craftbook.bukkit.CraftBookPlugin;
import com.sk89q.craftbook.util.EventUtil;
import com.sk89q.craftbook.util.LocationUtil;
import com.sk89q.craftbook.util.ProtectionUtil;
import com.sk89q.craftbook.util.SignUtil;
import com.sk89q.craftbook.util.events.MechanicInteractEvent;
import com.sk89q.craftbook.util.events.MechanicInteractEvent.Result;
import com.sk89q.util.yaml.YAMLProcessor;

public class HiddenSwitch extends AbstractCraftBookMechanic {

    private static HiddenSwitch instance;

    private final HiddenSwitchBinder binder = new HiddenSwitchBinder();

    @Override
    public boolean enable() {

        instance = this;
        return true;
    }

    @Override
    public void disable() {

        if (instance == this) instance = null;
    }

    /**
     * Sets a key after the player clicked the confirm button in chat.
     *
     * @param player The player
     * @param id The id of the request
     */
    public static void confirmKey(Player player, int id) {

        if (instance != null) instance.binder.confirm(player, id, instance.keyMatch);
    }

    static boolean isValidWallSign(Block b) {

        // Must be Wall Sign
        if (b == null || !SignUtil.isWallSign(b)) return false;
        ChangedSign s = CraftBookBukkitUtil.toChangedSign(b);

        return s.getLine(1).equalsIgnoreCase("[X]");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSignChange(SignChangeEvent event) {

        if(!EventUtil.passesFilter(event)) return;

        // Only the front of the sign is used.
        if(event.getSide() != Side.FRONT) return;

        if(!event.getLine(1).equalsIgnoreCase("[x]")) {
            binder.onOtherSignChange(event);
            return;
        }
        CraftBookPlayer lplayer = CraftBookPlugin.inst().wrapPlayer(event.getPlayer());
        if(!lplayer.hasPermission("craftbook.mech.hiddenswitch")) {
            if(CraftBookPlugin.inst().getConfiguration().showPermissionMessages)
                lplayer.printError("mech.create-permission");
            SignUtil.cancelSign(event);
            return;
        }

        event.setLine(1, "[X]");

        if(SignUtil.isWallSign(event.getBlock()))
            binder.onSignChange(event, lplayer, keyMatch);
    }

    /**
     * Finds the hidden switch that a player would use by right clicking a block. Call it on the main thread.
     *
     * @param clicked The block they click, not the sign behind it
     * @param face The side they click
     * @return The sign of the switch, or null if there is none or hidden switches are turned off
     */
    public static HiddenSwitchSign find(Block clicked, BlockFace face) {

        return instance == null ? null : instance.findSign(clicked, face);
    }

    private HiddenSwitchSign findSign(Block switchBlock, BlockFace eventFace) {

        Block sign = null;
        if(anyside) {
            for(BlockFace face : LocationUtil.getDirectFaces()) {
                if(isSignOn(switchBlock, face)) {
                    sign = switchBlock.getRelative(face);
                    break;
                }
            }
        } else if(isSignOn(switchBlock, eventFace.getOppositeFace()))
            sign = switchBlock.getRelative(eventFace.getOppositeFace());

        if(!isValidWallSign(sign))
            return null;

        ChangedSign s = CraftBookBukkitUtil.toChangedSign(sign);
        return new HiddenSwitchSign(sign, HiddenSwitchLock.read(s), s.getLine(2).trim(), keyMatch);
    }

    private static boolean isSignOn(Block block, BlockFace face) {

        Block sign = block.getRelative(face);
        return SignUtil.isWallSign(sign) && ((WallSign) sign.getBlockData()).getFacing() == face;
    }

    public boolean testBlock(Block switchBlock, BlockFace eventFace, Player player) {

        HiddenSwitchSign sign = findSign(switchBlock, eventFace);
        if(sign == null)
            return false;

        CraftBookPlayer lplayer = CraftBookPlugin.inst().wrapPlayer(player);

        if (!sign.isInGroup(player)) {
            lplayer.printError("mech.group");
            report(player, switchBlock, Result.WRONG_GROUP);
            return true;
        }

        HiddenSwitchUseEvent event = new HiddenSwitchUseEvent(player, switchBlock, sign);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled())
            return true;

        boolean hasKey = sign.isOpenedBy(player);
        if (event.isKeyBypassed() || hasKey) {
            toggleSwitches(sign.getBlock(), eventFace.getOppositeFace());
            lplayer.print("mech.hiddenswitch.toggle");
            report(player, switchBlock, !sign.isLocked() ? Result.TOGGLED : hasKey ? Result.OPENED_WITH_KEY : Result.OPENED_WITHOUT_KEY);
        } else if (sign.lock().state() == HiddenSwitchLock.State.KEY_LOST) {
            lplayer.printError("mech.hiddenswitch.lost");
            report(player, switchBlock, Result.KEY_LOST);
        } else {
            lplayer.printError("mech.hiddenswitch.key");
            report(player, switchBlock, Result.WRONG_KEY);
        }

        return !lplayer.isSneaking();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent event) {

        if (!EventUtil.passesFilter(event))
            return;

        if(event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;

        if(event.useInteractedBlock() != Event.Result.DENY && isValidWallSign(event.getClickedBlock())
                && binder.onSignClick(event.getPlayer(), event.getClickedBlock(), keyMatch)) {
            event.setCancelled(true);
            return;
        }

        if (!(event.getBlockFace() == BlockFace.EAST || event.getBlockFace() == BlockFace.WEST
                || event.getBlockFace() == BlockFace.NORTH || event.getBlockFace() == BlockFace.SOUTH
                || event.getBlockFace() == BlockFace.UP || event.getBlockFace() == BlockFace.DOWN))
            return;

        if (!isValidWallSign(event.getClickedBlock().getRelative(1, 0, 0))
                && !isValidWallSign(event.getClickedBlock().getRelative(-1, 0, 0))
                && !isValidWallSign(event.getClickedBlock().getRelative(0, 0, 1))
                && !isValidWallSign(event.getClickedBlock().getRelative(0, 0, -1)))
            return;

        if(!CraftBookPlugin.inst().wrapPlayer(event.getPlayer()).hasPermission("craftbook.mech.hiddenswitch.use")) {
            reportIfSwitch(event, Result.NO_PERMISSION);
            return;
        }

        if(!ProtectionUtil.canUse(event.getPlayer(), event.getClickedBlock().getLocation(), event.getBlockFace(), event.getAction())) {
            reportIfSwitch(event, Result.PROTECTED);
            return;
        }

        if(testBlock(event.getClickedBlock(), event.getBlockFace(), event.getPlayer()))
            event.setCancelled(true);
    }

    /** The sign next to the block may belong to another block, so look for the one this click would use. */
    private void reportIfSwitch(PlayerInteractEvent event, Result result) {

        if (findSign(event.getClickedBlock(), event.getBlockFace()) != null)
            report(event.getPlayer(), event.getClickedBlock(), result);
    }

    static void report(Player player, Block block, Result result) {

        MechanicInteractEvent.call(player, block, "HIDDEN_SWITCH", result);
    }

    private static void toggleSwitches(Block sign, BlockFace direction) {

        BlockFace[] checkFaces = new BlockFace[4];
        checkFaces[0] = BlockFace.UP;
        checkFaces[1] = BlockFace.DOWN;

        switch (direction) {
            case EAST:
            case WEST:
                checkFaces[2] = BlockFace.NORTH;
                checkFaces[3] = BlockFace.SOUTH;
                break;
            default:
                checkFaces[2] = BlockFace.EAST;
                checkFaces[3] = BlockFace.WEST;
                break;
        }

        for (BlockFace blockFace : checkFaces) {
            final Block checkBlock = sign.getRelative(blockFace);

            if (checkBlock.getType() == Material.LEVER) {
                Powerable powerable = (Powerable) checkBlock.getBlockData();
                powerable.setPowered(!powerable.isPowered());
                checkBlock.setBlockData(powerable);
            } else if (Tag.BUTTONS.getValues().contains(checkBlock.getType())) {
                Powerable powerable = (Powerable) checkBlock.getBlockData();
                powerable.setPowered(true);
                checkBlock.setBlockData(powerable);
                powerable.setPowered(false);
                Runnable turnOff = () -> checkBlock.setBlockData(powerable);
                Bukkit.getScheduler().runTaskLater(CraftBookPlugin.inst(), turnOff, Tag.WOODEN_BUTTONS.getValues().contains(checkBlock.getType()) ? 30L : 20L);
            }
        }
    }

    private boolean anyside;
    private HiddenSwitchKey.Match keyMatch = HiddenSwitchKey.Match.META;

    @Override
    public void loadConfiguration (YAMLProcessor config, String path) {

        config.setComment(path + "any-side", "Allows the Hidden Switch to be activated from any side of the block.");
        anyside = config.getBoolean(path + "any-side", true);

        config.setComment(path + "key-match", "How much of an item has to match the key of a Hidden Switch. ITEM checks only the item type, NAME also checks the name, and META also checks the lore, enchantments and book contents.");
        String match = config.getString(path + "key-match", "META");
        keyMatch = HiddenSwitchKey.Match.parse(match);
        if (keyMatch == null) {
            CraftBookPlugin.logger().warning("\"" + match + "\" is not a valid key-match for HiddenSwitch. Use ITEM, NAME or META. Using META for now.");
            keyMatch = HiddenSwitchKey.Match.META;
        }
    }
}