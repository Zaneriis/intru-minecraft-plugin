package com.intrus.command;

import com.intrus.config.ConfigService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Commande {@code /intrus}. Pour l'instant : {@code /intrus config [clé [valeur]]}. */
public final class IntrusCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "intrus.admin";

    private final ConfigService config;

    public IntrusCommand(ConfigService config) {
        this.config = config;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Component.text("Utilisation : /intrus config [clé [valeur]]", NamedTextColor.GRAY));
            return true;
        }
        if (!args[0].equalsIgnoreCase("config")) {
            sender.sendMessage(Component.text("Sous-commande inconnue : " + args[0], NamedTextColor.RED));
            return true;
        }
        if (!sender.hasPermission(ADMIN)) {
            sender.sendMessage(Component.text("Tu n'as pas la permission.", NamedTextColor.RED));
            return true;
        }
        switch (args.length) {
            case 1 -> config.keys().forEach(key -> sender.sendMessage(
                    Component.text(key + " = " + config.get(key).orElse("?"), NamedTextColor.YELLOW)));
            case 2 -> sender.sendMessage(config.get(args[1])
                    .map(value -> Component.text(args[1] + " = " + value, NamedTextColor.YELLOW))
                    .orElseGet(() -> Component.text("Clé inconnue : " + args[1], NamedTextColor.RED)));
            default -> {
                ConfigService.Result result = config.set(args[1], args[2]);
                sender.sendMessage(Component.text(
                        result.message(), result.ok() ? NamedTextColor.GREEN : NamedTextColor.RED));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ADMIN)) {
            return out;
        }
        if (args.length == 1 && "config".startsWith(args[0].toLowerCase(Locale.ROOT))) {
            out.add("config");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("config")) {
            for (String key : config.keys()) {
                if (key.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(key);
                }
            }
        }
        return out;
    }
}
