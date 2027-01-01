package com.shyamstudio.celestcombatXtra.listeners;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.configs.RestrictionConfigPaths;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;
import com.shyamstudio.celestcombatXtra.language.MessageService;


public class EnderchestLister implements Listener {

    private final CelestCombatPro plugin;
    private final CombatManager combatManager;
    private final MessageService messageService;

    public EnderchestLister(CelestCombatPro plugin) {
        this.plugin = plugin;
        this.combatManager = plugin.getCombatManager();
        this.messageService = plugin.getMessageService();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!isRegearingEnabled()) return;

        Player player = event.getPlayer();
        if (!combatManager.isInCombat(player)) return;

        ItemStack handItem = event.getItem();
        if (isBundle(handItem) && isBlockBundleAccessEnabled() && event.getAction().isRightClick()
                && !UseCooldowns.clicksBlockNotItem(event)) {
            event.setUseItemInHand(Event.Result.DENY); // using a bundle throws out its contents
            messageService.sendMessage(player, "combat_bundle_blocked");
        }

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null) {
            return;
        }
        if (clickedBlock.getType() == Material.ENDER_CHEST && isBlockEnderchestEnabled()) {
            event.setCancelled(true);
            messageService.sendMessage(player, "combat_enderchest_blocked");
            return;
        }

        if (Tag.SHULKER_BOXES.isTagged(clickedBlock.getType()) && isBlockShulkerBoxesEnabled()) {
            event.setCancelled(true);
            messageService.sendMessage(player, "combat_shulker_blocked");
        }
    }

    /** Bundles have no menu of their own: items go in and out by clicking in any inventory. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!isBlockBundleAccessEnabled()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT) return;

        ItemStack cursor = event.getCursor();
        ItemStack slot = event.getCurrentItem();
        if (!isBundle(cursor) && !isBundle(slot)) return;
        boolean cursorEmpty = cursor == null || cursor.getType().isAir();
        boolean slotEmpty = slot == null || slot.getType().isAir();
        boolean putsIn = !cursorEmpty && !slotEmpty;
        boolean takesOut = click == ClickType.RIGHT && (cursorEmpty || slotEmpty);
        if ((!putsIn && !takesOut) || !combatManager.isInCombat(player)) return;

        event.setCancelled(true);
        messageService.sendMessage(player, "combat_bundle_blocked");
    }

    private String regearingRoot() {
        return RestrictionConfigPaths.regearingRoot(plugin.getConfig());
    }

    private boolean isRegearingEnabled() {
        return isBlockEnderchestEnabled() || isBlockShulkerBoxesEnabled() || isBlockBundleAccessEnabled();
    }

    private boolean isBlockEnderchestEnabled() {
        String rg = regearingRoot();
        return plugin.getConfig().getBoolean(rg + ".block_enderchest",
                plugin.getConfig().getBoolean("combat.block_enderchest", true));
    }

    private boolean isBlockShulkerBoxesEnabled() {
        return plugin.getConfig().getBoolean(regearingRoot() + ".block_shulker_boxes", true);
    }

    private boolean isBlockBundleAccessEnabled() {
        return plugin.getConfig().getBoolean(regearingRoot() + ".block_bundle_access", true);
    }

    private boolean isBundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE"); // dyed ones too
    }
}
