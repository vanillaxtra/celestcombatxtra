package com.shyamstudio.celestcombatXtra.features.poi;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;
import java.util.Locale;

/** Resolves whether a command is blocked for a combat-tagged player, including POI overrides. */
public final class PoiCommandRules {

  private PoiCommandRules() {}

  /**
   * @param command bare command label without leading slash (may include namespace:cmd)
   * @param poi active POI or null
   * @return true if the command should be cancelled
   */
  public static boolean shouldBlock(FileConfiguration config, String command, PoiDefinition poi) {
    if (command == null || command.isBlank()) {
      return false;
    }
    String cmd = command.toLowerCase(Locale.ROOT);

    String mode = config.getString("combat.command_block_mode", "blacklist");
    if (poi != null && poi.commandBlockMode() != null && !poi.commandBlockMode().isBlank()) {
      mode = poi.commandBlockMode();
    }
    mode = mode.toLowerCase(Locale.ROOT);

    boolean block;
    if ("blacklist".equals(mode)) {
      block = matchesAny(cmd, config.getStringList("combat.blocked_commands"));
    } else {
      block = !matchesAny(cmd, config.getStringList("combat.allowed_commands"));
    }

    if (poi == null) {
      return block;
    }

    if (matchesAny(cmd, poi.unblockedCommands())) {
      block = false;
    }
    if (matchesAny(cmd, poi.blockedCommands())) {
      block = true;
    }
    return block;
  }

  private static boolean matchesAny(String command, List<String> patterns) {
    if (patterns == null || patterns.isEmpty()) {
      return false;
    }
    for (String pattern : patterns) {
      if (pattern == null || pattern.isBlank()) {
        continue;
      }
      String p = pattern.toLowerCase(Locale.ROOT).trim();
      if (p.endsWith("*")) {
        String prefix = p.substring(0, p.length() - 1);
        if (command.startsWith(prefix)) {
          return true;
        }
      } else if (command.equals(p)) {
        return true;
      }
    }
    return false;
  }
}
