package com.shyamstudio.celestcombatXtra.commands.subcommands;

import org.bukkit.command.CommandSender;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.commands.BaseCommand;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ReloadCommand extends BaseCommand {

    public ReloadCommand(CelestCombatPro plugin) {
        super(plugin);
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!checkSender(sender)) {
            return true;
        }

        List<String> skippedReserved = plugin.reloadEverything();
        if (!skippedReserved.isEmpty()) {
            messageService.sendMessage(sender, "config_reload_skipped_reserved_cooldown_items",
                    Map.of("materials", String.join(", ", skippedReserved)));
        }

        // Send success message
        messageService.sendMessage(sender, "config_reloaded");

        return true;
    }

    @Override
    public String getPermission() {
        return "celestcombatxtra.command.use";
    }

    @Override
    public boolean isPlayerOnly() {
        return false; // Allow console to reload the plugin
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return new ArrayList<>(); // No tab completion needed for reload
    }
}