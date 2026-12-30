package com.shyamstudio.celestcombatXtra.features.itemlimit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The limits under {@code item_limiter.limits}: single items ({@code item: 3}) and groups that share one amount. */
public final class ItemLimits {

  public static final String PATH = "item_limiter.limits";

  public record Limit(String key, int amount, Set<Material> items, boolean group) {
    public String displayName() {
      return key.toLowerCase(Locale.ROOT).replace("minecraft:", "").replace('_', ' ');
    }

    public Material icon() {
      return items.iterator().next();
    }
  }

  private final CelestCombatPro plugin;
  private volatile Map<String, Limit> byKey = Map.of();
  private volatile Map<Material, Limit> byItem = Map.of();

  public ItemLimits(CelestCombatPro plugin) {
    this.plugin = plugin;
  }

  public void reload() {
    Map<String, Limit> parsed = parse(plugin.getConfig().getConfigurationSection(PATH), new ArrayList<>());
    Map<Material, Limit> items = new EnumMap<>(Material.class);
    for (Limit limit : parsed.values()) {
      for (Material item : limit.items()) {
        items.putIfAbsent(item, limit);
      }
    }
    byKey = parsed;
    byItem = items;
  }

  public Collection<Limit> all() {
    return byKey.values();
  }

  public boolean isEmpty() {
    return byItem.isEmpty();
  }

  /** The limit this item counts towards, or null. */
  public Limit of(Material item) {
    return byItem.get(item);
  }

  /** Finds a limit by its config name or by an item it covers, or null. */
  public Limit find(String name) {
    for (Limit limit : byKey.values()) {
      if (limit.key().equalsIgnoreCase(name)) return limit;
    }
    Material item = Material.matchMaterial(name);
    return item == null ? null : of(item);
  }

  public Limit setAmount(Limit limit, int amount) {
    String path = PATH + "." + limit.key();
    save(limit.group() ? path + ".amount" : path, Math.max(0, amount));
    return byKey.get(limit.key());
  }

  /** Limits a single item. An item that belongs to a group changes the group's shared amount. */
  public Limit setAmount(Material item, int amount) {
    Limit existing = of(item);
    if (existing != null) return setAmount(existing, amount);
    save(PATH + "." + item.getKey().getKey(), Math.max(0, amount));
    return of(item);
  }

  public void remove(Limit limit) {
    save(PATH + "." + limit.key(), null);
  }

  private void save(String path, Object value) {
    plugin.getConfig().set(path, value);
    plugin.saveConfig();
    reload();
  }

  /** Reads every usable limit; anything wrong is described in {@code issues} and skipped. */
  public static Map<String, Limit> parse(ConfigurationSection section, List<String> issues) {
    Map<String, Limit> out = new LinkedHashMap<>();
    if (section == null) return out;
    Map<Material, String> owners = new EnumMap<>(Material.class);
    for (String key : section.getKeys(false)) {
      String path = PATH + "." + key;
      ConfigurationSection group = section.getConfigurationSection(key);
      Object amount = group == null ? section.get(key) : group.get("amount");
      if (!(amount instanceof Number number)) {
        issues.add(path + (group == null ? "" : ".amount") + " must be a whole number");
        continue;
      }
      Set<Material> items = EnumSet.noneOf(Material.class);
      for (String name : group == null ? List.of(key) : group.getStringList("items")) {
        Set<Material> found = match(name);
        if (found.isEmpty()) issues.add(path + " has unknown item '" + name + "' (use ids like golden_apple)");
        items.addAll(found);
      }
      if (items.isEmpty()) {
        if (group != null && group.getStringList("items").isEmpty()) issues.add(path + " needs an items list");
        continue;
      }
      for (Material item : items) {
        String owner = owners.putIfAbsent(item, key);
        if (owner != null) {
          issues.add(item.getKey().getKey() + " is in two limits, only '" + owner + "' counts it, not '" + key + "'");
        }
      }
      out.put(key, new Limit(key, Math.max(0, number.intValue()), items, group != null));
    }
    return out;
  }

  /** One item id, or several with {@code *}, such as {@code *_helmet}. */
  private static Set<Material> match(String name) {
    Set<Material> found = EnumSet.noneOf(Material.class);
    if (!name.contains("*")) {
      Material item = Material.matchMaterial(name);
      if (item != null && item.isItem() && !item.isAir()) found.add(item);
      return found;
    }
    String glob = name.toLowerCase(Locale.ROOT).replace("minecraft:", "");
    Pattern pattern = Pattern.compile(("\\Q" + glob + "\\E").replace("*", "\\E.*\\Q"));
    for (Material item : Material.values()) {
      if (!item.isLegacy() && item.isItem() && !item.isAir()
          && pattern.matcher(item.name().toLowerCase(Locale.ROOT)).matches()) {
        found.add(item);
      }
    }
    return found;
  }
}
