package com.shyamstudio.celestcombatXtra.commands.subcommands;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.CelestCombatXtra;
import com.shyamstudio.celestcombatXtra.commands.BaseCommand;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimitMenu;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimits.Limit;
import com.shyamstudio.celestcombatXtra.listeners.ItemLimiterListener;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** {@code /ccx itemLimit}: menu for players, plus set, remove, list, on and off. */
public class ItemLimitCommand extends BaseCommand {

  public ItemLimitCommand(CelestCombatPro plugin) {
    super(plugin);
  }

  @Override
  public boolean execute(CommandSender sender, String[] args) {
    if (!checkSender(sender) || !(plugin instanceof CelestCombatXtra xtra)) return true;
    ItemLimiterListener limiter = xtra.getItemLimiterListener();

    if (args.length == 0) {
      if (sender instanceof Player player) {
        xtra.getItemLimitMenu().open(player);
      } else {
        list(sender, limiter);
      }
      return true;
    }
    switch (args[0].toLowerCase(Locale.ROOT)) {
      case "set" -> set(sender, limiter, args);
      case "remove" -> remove(sender, limiter, args);
      case "list" -> list(sender, limiter);
      case "on" -> toggle(sender, limiter, true);
      case "off" -> toggle(sender, limiter, false);
      default -> messageService.sendMessage(sender, "item_limit_usage");
    }
    return true;
  }

  private void set(CommandSender sender, ItemLimiterListener limiter, String[] args) {
    int amount = args.length < 2 ? -1 : parseAmount(args[1]);
    String name = args.length > 2 ? args[2] : heldItem(sender);
    if (amount < 0 || name == null || args.length > 3) {
      messageService.sendMessage(sender, "item_limit_usage");
      return;
    }
    Limit limit = limiter.limits().find(name);
    if (limit != null) {
      limit = limiter.limits().setAmount(limit, amount);
    } else {
      Material item = Material.matchMaterial(name);
      if (item == null || !item.isItem() || item.isAir()) {
        messageService.sendMessage(sender, "item_limit_unknown", Map.of("item", name));
        return;
      }
      limit = limiter.limits().setAmount(item, amount);
    }
    limiter.reloadLimits();
    messageService.sendMessage(sender, amount == 0 ? "item_limit_banned" : "item_limit_set",
        Map.of("item", limit.displayName(), "amount", String.valueOf(amount)));
    if (!isOn()) messageService.sendMessage(sender, "item_limit_off_hint");
  }

  private void remove(CommandSender sender, ItemLimiterListener limiter, String[] args) {
    String name = args.length > 1 ? args[1] : heldItem(sender);
    if (name == null) {
      messageService.sendMessage(sender, "item_limit_usage");
      return;
    }
    Limit limit = limiter.limits().find(name);
    if (limit == null) {
      messageService.sendMessage(sender, "item_limit_none", Map.of("item", name));
      return;
    }
    limiter.limits().remove(limit);
    messageService.sendMessage(sender, "item_limit_removed", Map.of("item", limit.displayName()));
  }

  private void list(CommandSender sender, ItemLimiterListener limiter) {
    if (limiter.limits().all().isEmpty()) {
      messageService.sendMessage(sender, "item_limit_list_empty");
    }
    for (Limit limit : limiter.limits().all()) {
      messageService.sendMessage(sender, "item_limit_list_entry",
          Map.of("item", limit.displayName(), "amount", String.valueOf(limit.amount())));
    }
    if (!isOn()) messageService.sendMessage(sender, "item_limit_off_hint");
  }

  private void toggle(CommandSender sender, ItemLimiterListener limiter, boolean on) {
    plugin.getConfig().set("item_limiter.enabled", on);
    plugin.saveConfig();
    limiter.reloadLimits();
    messageService.sendMessage(sender, on ? "item_limit_enabled" : "item_limit_disabled");
  }

  private boolean isOn() {
    return plugin.getConfig().getBoolean("item_limiter.enabled", false);
  }

  private static String heldItem(CommandSender sender) {
    if (!(sender instanceof Player player)) return null;
    Material held = player.getInventory().getItemInMainHand().getType();
    return held.isAir() ? null : held.getKey().getKey();
  }

  private static int parseAmount(String text) {
    try {
      return Integer.parseInt(text);
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  @Override
  public String getPermission() {
    return ItemLimitMenu.PERMISSION;
  }

  @Override
  public boolean isPlayerOnly() {
    return false;
  }

  @Override
  public List<String> tabComplete(CommandSender sender, String[] args) {
    if (!(plugin instanceof CelestCombatXtra xtra)) return List.of();
    String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
    Stream<String> limited = xtra.getItemLimiterListener().limits().all().stream().map(Limit::key);
    Stream<String> options = switch (args.length) {
      case 1 -> Stream.of("set", "remove", "list", "on", "off");
      case 2 -> switch (args[0].toLowerCase(Locale.ROOT)) {
        case "set" -> Stream.of("0", "1", "3", "16", "64");
        case "remove" -> limited;
        default -> Stream.empty();
      };
      case 3 -> "set".equalsIgnoreCase(args[0]) && typed.length() > 0
          ? Stream.concat(limited, Stream.of(Material.values())
              .filter(m -> !m.isLegacy() && m.isItem() && !m.isAir()).map(m -> m.getKey().getKey()))
          : "set".equalsIgnoreCase(args[0]) ? limited : Stream.empty();
      default -> Stream.empty();
    };
    return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).distinct().limit(100).toList();
  }
}
