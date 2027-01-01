package com.shyamstudio.celestcombatXtra.listeners;

import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.configs.DedicatedModuleMaterials;
import com.shyamstudio.celestcombatXtra.configs.RestrictionConfigPaths;
import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;

import net.md_5.bungee.api.chat.TextComponent;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@RequiredArgsConstructor
public class ItemRestrictionListener implements Listener {
    private final CelestCombatPro plugin;
    private final CombatManager combatManager;

    private final Set<String> warnedDedicatedDisabled = new HashSet<>();

    public static String formatItemName(Material material) {
        if (material == null) {
            return "Unknown Item";
        }

        String[] words = material.name().split("_");
        StringBuilder formattedName = new StringBuilder();

        for (String word : words) {
            formattedName
                    .append(word.substring(0, 1).toUpperCase())
                    .append(word.substring(1).toLowerCase())
                    .append(" ");
        }

        return formattedName.toString().trim();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerItemConsume(PlayerItemConsumeEvent event) {
        if (isBlocked(event.getPlayer(), event.getItem(), true)) {
            event.setCancelled(true);
        }
    }

    // Everything that is not eaten or drunk: thrown potions, bows, blocks, rockets, buckets...
    // Clicks in the air arrive already "cancelled", so look at the item result instead.
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY) return;
        // Opening a chest still works, and says nothing about the item in hand
        if (isBlocked(event.getPlayer(), event.getItem(), !UseCooldowns.clicksBlockNotItem(event))) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player player && event.getHand() != null
                && isBlocked(player, player.getInventory().getItem(event.getHand()), true)) {
            event.setCancelled(true);
        }
    }

    /** {@code tell}: also message the player and show the hotbar sweep when the answer is yes. */
    private boolean isBlocked(Player player, ItemStack item, boolean tell) {
        if (item == null || item.getType().isAir() || !isDisabledItemsEnabled()) return false;
        if (!combatManager.isInCombat(player) || !isItemDisabled(item.getType(), getDisabledItemsList())) return false;
        if (!tell) return true;

        UseCooldowns.applyUseCooldownIfKnown(player, item.getType());
        sendRestrictionActionBar(player, "item_use_blocked_in_combat",
                Map.of("player", player.getName(), "item", formatItemName(item.getType())));
        return true;
    }

    private boolean isItemDisabled(Material itemType, List<String> disabledItems) {
        if (DedicatedModuleMaterials.hasDedicatedModule(itemType)) {
            return false;
        }
        return disabledItems.stream()
                .anyMatch(disabledItem ->
                        itemType.name().equalsIgnoreCase(disabledItem)
                                || itemType.name().contains(disabledItem.toUpperCase(Locale.ROOT))
                );
    }

    private String itemRestrictionsRoot() {
        return RestrictionConfigPaths.itemRestrictionsRoot(plugin.getConfig());
    }

    private List<String> getDisabledItemsList() {
        String root = itemRestrictionsRoot();
        List<String> disabledItems = plugin.getConfig().getStringList(root + ".disabled_items.items");
        if (disabledItems.isEmpty()) {
            disabledItems = plugin.getConfig().getStringList(root + ".disabled_items");
        }
        return DedicatedModuleMaterials.filterDisabledItemNames(disabledItems, name -> {
            String key = name.toUpperCase();
            if (warnedDedicatedDisabled.add(key)) {
                plugin.getLogger().warning(
                    "[CelestCombatXtra] Ignoring disabled_items entry for " + name
                        + " — use " + DedicatedModuleMaterials.dedicatedSectionHint(name) + " instead.");
            }
        });
    }

    private boolean isDisabledItemsEnabled() {
        String root = itemRestrictionsRoot();
        return plugin.getConfig().getBoolean(root + ".enabled", false);
    }

    private void sendRestrictionActionBar(Player player, String key, Map<String, String> placeholders) {
        if (player == null || key == null) return;
        String actionBar = plugin.getLanguageManager().getActionBar(key, placeholders);
        if (actionBar != null) {
            plugin.sendActionBar(player, TextComponent.fromLegacyText(actionBar));
        } else {
            plugin.getMessageService().sendMessage(player, key, placeholders);
        }
    }
}
