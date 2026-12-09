package com.shyamstudio.celestcombatXtra.commands.subcommands;

import org.bukkit.command.CommandSender;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.commands.BaseCommand;
import com.shyamstudio.celestcombatXtra.configs.ConfigValidator;

import java.util.ArrayList;
import java.util.List;

public class ValidateCommand extends BaseCommand {

  public ValidateCommand(CelestCombatPro plugin) {
    super(plugin);
  }

  @Override
  public boolean execute(CommandSender sender, String[] args) {
    if (!checkSender(sender)) {
      return true;
    }
    List<String> issues = ConfigValidator.collectIssues(plugin);
    if (issues.isEmpty()) {
      messageService.sendMessage(sender, "config_validate_ok");
      return true;
    }
    sender.sendMessage("CelestCombat Xtra config (" + issues.size() + " issue(s)):");
    for (String issue : issues) {
      sender.sendMessage(" - " + issue);
    }
    return true;
  }

  @Override
  public String getPermission() {
    return "celestcombatxtra.command.use";
  }

  @Override
  public boolean isPlayerOnly() {
    return false;
  }

  @Override
  public List<String> tabComplete(CommandSender sender, String[] args) {
    return new ArrayList<>();
  }
}
