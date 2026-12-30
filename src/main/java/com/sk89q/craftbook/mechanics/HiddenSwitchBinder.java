package com.sk89q.craftbook.mechanics;

import com.sk89q.craftbook.ChangedSign;
import com.sk89q.craftbook.CraftBookPlayer;
import com.sk89q.craftbook.bukkit.CraftBookPlugin;
import com.sk89q.craftbook.bukkit.util.CraftBookBukkitUtil;
import com.sk89q.craftbook.util.ProtectionUtil;
import com.sk89q.craftbook.util.events.MechanicInteractEvent.Result;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sets the keys of {@link HiddenSwitch} signs, either from the text typed on line 1, or by right clicking the sign with
 * the key and confirming it in chat.
 */
class HiddenSwitchBinder {

    private static final long CONFIRM_MILLIS = 30_000;
    private static final long REPEAT_MILLIS = 5_000;
    private static final double CONFIRM_DISTANCE = 10;

    /**
     * A key waiting to be confirmed.
     *
     * @param convert Whether to hide the key an old sign already has, instead of setting a new one
     */
    private record Request(int id, Block sign, HiddenSwitchKey key, boolean convert, long time) { }

    private final Map<UUID, Request> requests = new HashMap<>();
    private int lastId;

    /**
     * Hides the key typed on line 1 of a hidden switch sign.
     *
     * <p>
     * The key is saved a tick later, for two reasons. Another plugin may still cancel the event, and the sign copier
     * overwrites the whole sign after the event. The switch stays locked until then.
     * </p>
     */
    void onSignChange(SignChangeEvent event, CraftBookPlayer player, HiddenSwitchKey.Match match) {

        String line = event.getLine(0) == null ? "" : event.getLine(0).trim();
        // The block still has the old text here.
        boolean hadKey = HiddenSwitch.isValidWallSign(event.getBlock()) && read(event.getBlock()).state() != HiddenSwitchLock.State.OPEN;

        if (HiddenSwitchLock.isMarker(line)) {
            afterChange(event, () -> {
                if (read(event.getBlock()).state() == HiddenSwitchLock.State.KEY_LOST)
                    player.printError("mech.hiddenswitch.lost-owner");
            });
        } else if (line.isEmpty()) {
            afterChange(event, () -> {
                save(event.getBlock(), HiddenSwitchLock::clear);
                player.print("mech.hiddenswitch.no-key");
                if (hadKey) HiddenSwitch.report(event.getPlayer(), event.getBlock(), Result.KEY_REMOVED);
            });
        } else {
            HiddenSwitchLock lock = HiddenSwitchLock.parse(line);
            if (lock.state() != HiddenSwitchLock.State.KEYED) {
                player.printError("mech.hiddenswitch.invalid-key");
                afterChange(event, () -> {
                    save(event.getBlock(), HiddenSwitchLock::clear);
                    if (hadKey) HiddenSwitch.report(event.getPlayer(), event.getBlock(), Result.KEY_REMOVED);
                });
                return;
            }

            event.setLine(0, HiddenSwitchLock.MARKER);
            // Variables are left as typed, so that their values aren't shown to someone who can't read them.
            String shown = line.contains("%") ? line : describe(lock.key(), match);
            afterChange(event, () -> {
                save(event.getBlock(), sign -> HiddenSwitchLock.store(sign, line));
                tell(event.getPlayer(), player, "mech.hiddenswitch.set", shown);
                HiddenSwitch.report(event.getPlayer(), event.getBlock(), Result.KEY_SET);
            });
        }
    }

    /**
     * Removes the stored key of a sign that is no longer a hidden switch, so that it can't come back later.
     */
    void onOtherSignChange(SignChangeEvent event) {

        if (event.getBlock().getState() instanceof Sign sign && HiddenSwitchLock.hasStoredKey(sign))
            Bukkit.getScheduler().runTask(CraftBookPlugin.inst(), () -> {
                if (!event.isCancelled() && event.getBlock().getState() instanceof Sign
                        && !HiddenSwitch.isValidWallSign(event.getBlock())) {
                    save(event.getBlock(), HiddenSwitchLock::clear);
                    HiddenSwitch.report(event.getPlayer(), event.getBlock(), Result.KEY_REMOVED);
                }
            });
    }

    private static void afterChange(SignChangeEvent event, Runnable action) {

        Bukkit.getScheduler().runTask(CraftBookPlugin.inst(), () -> {
            if (!event.isCancelled() && HiddenSwitch.isValidWallSign(event.getBlock())) action.run();
        });
    }

    /**
     * Asks a player to confirm the item in their main hand as the key of a sign. The whole item is compared with the
     * current key, so that a key can be replaced by a similar item whatever the match mode is.
     *
     * @return If the click was used
     */
    boolean onSignClick(Player player, Block sign, HiddenSwitchKey.Match match) {

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir() || player.isSneaking()) return false;

        HiddenSwitchKey held = HiddenSwitchKey.of(item);
        if (held == null) return false;

        HiddenSwitchLock lock = read(sign);
        boolean opens = lock.state() == HiddenSwitchLock.State.KEYED && lock.key().matches(held, HiddenSwitchKey.Match.META);
        boolean convert = opens && !hasStoredKey(sign);
        if (!convert && !held.isBindable()) return false;

        Request last = requests.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (last != null && last.sign.equals(sign) && last.key.equals(held) && last.convert == convert
                && now - last.time < REPEAT_MILLIS)
            return true; // The mouse button is being held down.

        if (!canSetKey(player, sign)) return false;

        CraftBookPlayer lplayer = CraftBookPlugin.inst().wrapPlayer(player);
        if (opens && !convert) {
            lplayer.print("mech.hiddenswitch.already-key");
            return true;
        }

        Request request = new Request(++lastId, sign, held, convert, now);
        requests.put(player.getUniqueId(), request);

        String message = convert ? "mech.hiddenswitch.confirm-hide"
                : lock.state() == HiddenSwitchLock.State.KEYED ? "mech.hiddenswitch.confirm-replace"
                : "mech.hiddenswitch.confirm-set";

        TextComponent button = new TextComponent(ChatColor.GREEN + lplayer.translate("mech.hiddenswitch.confirm-button"));
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/craftbook confirmkey " + request.id));
        player.spigot().sendMessage(new TextComponent(format(lplayer, message, describe(held, match)) + ' '), button);
        return true;
    }

    /**
     * Sets a key that a player confirmed.
     *
     * @param id The id of the request, so that an old button can't confirm a newer one
     */
    void confirm(Player player, int id, HiddenSwitchKey.Match match) {

        CraftBookPlayer lplayer = CraftBookPlugin.inst().wrapPlayer(player);

        Request request = requests.get(player.getUniqueId());
        if (request == null || request.id != id || System.currentTimeMillis() - request.time > CONFIRM_MILLIS) {
            lplayer.printError("mech.hiddenswitch.confirm-expired");
            return;
        }

        if (!request.key.equals(HiddenSwitchKey.of(player.getInventory().getItemInMainHand()))) {
            lplayer.printError("mech.hiddenswitch.confirm-item");
            return;
        }

        if (!player.getWorld().equals(request.sign.getWorld())
                || player.getLocation().distance(request.sign.getLocation()) > CONFIRM_DISTANCE) {
            lplayer.printError("mech.hiddenswitch.confirm-far");
            return;
        }

        requests.remove(player.getUniqueId());

        if (!HiddenSwitch.isValidWallSign(request.sign) || !canSetKey(player, request.sign)) {
            lplayer.printError("mech.hiddenswitch.confirm-expired");
            return;
        }

        if (request.convert) {
            // Keep the text, which may contain wildcards that the item doesn't.
            String text = CraftBookBukkitUtil.toChangedSign(request.sign).getRawLine(0).trim();
            HiddenSwitchLock lock = read(request.sign);
            if (hasStoredKey(request.sign) || lock.state() != HiddenSwitchLock.State.KEYED
                    || !lock.key().matches(request.key, HiddenSwitchKey.Match.META)) {
                lplayer.printError("mech.hiddenswitch.confirm-expired");
                return;
            }
            save(request.sign, sign -> HiddenSwitchLock.store(sign, text));
        } else
            save(request.sign, sign -> HiddenSwitchLock.store(sign, request.key));

        tell(player, lplayer, "mech.hiddenswitch.set", describe(request.key, match));
        HiddenSwitch.report(player, request.sign, Result.KEY_SET);
    }

    /**
     * Checks breaking rather than placing, because other plugins let players place signs where they can't build.
     */
    private static boolean canSetKey(Player player, Block sign) {

        return CraftBookPlugin.inst().wrapPlayer(player).hasPermission("craftbook.mech.hiddenswitch")
                && ProtectionUtil.canBuild(player, sign, false);
    }

    private static HiddenSwitchLock read(Block sign) {

        return HiddenSwitchLock.read(CraftBookBukkitUtil.toChangedSign(sign));
    }

    private static boolean hasStoredKey(Block sign) {

        ChangedSign changedSign = CraftBookBukkitUtil.toChangedSign(sign);
        return HiddenSwitchLock.hasStoredKey(changedSign.getSign());
    }

    private static void save(Block block, Consumer<Sign> change) {

        Sign sign = (Sign) block.getState();
        change.accept(sign);
        if (HiddenSwitchLock.hasStoredKey(sign)) sign.getSide(Side.FRONT).setLine(0, HiddenSwitchLock.MARKER);
        sign.update(true, false);
    }

    private static void tell(Player player, CraftBookPlayer lplayer, String message, String item) {

        player.sendMessage(format(lplayer, message, item));
    }

    private static String format(CraftBookPlayer lplayer, String message, String item) {

        String text = ChatColor.translateAlternateColorCodes('&', lplayer.translate(message));
        return ChatColor.GOLD + text.replace("%item%", ChatColor.YELLOW + item + ChatColor.GOLD);
    }

    /**
     * Describes a key to the player who sets it, such as <code>Tripwire Hook "Cellar Key"</code>. The name is
     * left out if it isn't checked.
     */
    private static String describe(HiddenSwitchKey key, HiddenSwitchKey.Match match) {

        StringBuilder type = new StringBuilder();
        for (String word : key.type().substring(key.type().indexOf(':') + 1).split("_"))
            type.append(type.isEmpty() ? "" : " ").append(word.substring(0, 1).toUpperCase()).append(word.substring(1));

        return key.name() == null || match == HiddenSwitchKey.Match.ITEM ? type.toString() : type + " \"" + key.name() + ChatColor.YELLOW + '"';
    }
}
