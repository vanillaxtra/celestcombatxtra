package com.shyamstudio.celestcombatXtra.listeners;

import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.configs.DedicatedModuleMaterials;
import com.shyamstudio.celestcombatXtra.configs.RestrictionConfigPaths;
import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;

import net.md_5.bungee.api.chat.TextComponent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
        if (!isDisabledItemsEnabled()) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (combatManager.isInCombat(player)) {
            List<String> disabledItems = getDisabledItemsList();

            if (isItemDisabled(item.getType(), disabledItems)) {
                event.setCancelled(true);
                UseCooldowns.applyUseCooldownIfKnown(player, item.getType());

                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("player", player.getName());
                placeholders.put("item", formatItemName(item.getType()));
                sendRestrictionActionBar(player, "item_use_blocked_in_combat", placeholders);
            }
        }
    }

    private boolean isItemDisabled(Material itemType, List<String> disabledItems) {
        if (DedicatedModuleMaterials.hasDedicatedModule(itemType)) {
            return false;
        }
        return disabledItems.stream()
                .anyMatch(disabledItem ->
                        itemType.name().equalsIgnoreCase(disabledItem)
                                || itemType.name().contains(disabledItem)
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
