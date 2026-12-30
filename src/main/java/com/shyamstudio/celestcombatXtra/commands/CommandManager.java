package com.shyamstudio.celestcombatXtra.commands;

import lombok.Getter;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.commands.subcommands.*;

import java.util.Map;
import java.util.TreeMap;

public class CommandManager implements CommandExecutor {
    private final CelestCombatPro plugin;
    @Getter
    private final Map<String, BaseCommand> commands = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final TabCompleter tabCompleter;

    public CommandManager(CelestCombatPro plugin) {
        this.plugin = plugin;
        this.tabCompleter = new TabCompleter(this);
    }

    public void registerCommands() {
        // Register existing subcommands
        registerCommand("reload", new ReloadCommand(plugin));
        registerCommand("tag", new TagCommand(plugin));
        registerCommand("help", new HelpCommand(plugin));
        registerCommand("removeTag", new RemoveTagCommand(plugin));
        registerCommand("killReward", new KillRewardCommand(plugin));
        registerCommand("newbieProtection", new NewbieProtectionCommand(plugin));
        registerCommand("config", new ConfigCommand(plugin));
        registerCommand("itemLimit", new ItemLimitCommand(plugin));
        registerCommand("validate", new ValidateCommand(plugin));

        // Register main command handler
        PluginCommand mainCommand = plugin.getCommand("celestcombat-xtra");
        if (mainCommand != null) {
            mainCommand.setExecutor(this);
            mainCommand.setTabCompleter(tabCompleter);
        }
    }

    private void registerCommand(String name, BaseCommand command) {
        commands.put(name, command);
    }

    @Override
    public boolean onCommand(CommandSender sender, org.bukkit.command.Command cmd, String label, String[] args) {
        if (args.length == 0) {
            // No arguments, show help
            commands.get("help").execute(sender, args);
            return true;
        }

        String subCommand = args[0];
        BaseCommand command = commands.get(subCommand);

        if (command == null) {
            // Unknown subcommand, show help
            commands.get("help").execute(sender, args);
            return true;
        }

        // Remove the subcommand from args array
        String[] subArgs = new String[args.length - 1];
        System.arraycopy(args, 1, subArgs, 0, args.length - 1);

        // Execute the subcommand
        return command.execute(sender, subArgs);
    }
}