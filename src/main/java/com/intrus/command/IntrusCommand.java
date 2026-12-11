package com.intrus.command;

import com.intrus.display.MessageKind;
import com.intrus.display.Style;
import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.config.ConfigService;
import com.intrus.game.GameManager;
import com.intrus.setup.SetupManager;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * Commande {@code /intrus}, réservée à l'hôte (permission {@code intrus.admin}) :
 * {@code start [force]}, {@code stop}, {@code skip}, {@code status}, {@code liste},
 * {@code spectateur <joueur>}, {@code joueur <joueur>}, {@code force <épreuve>}, {@code setintrus <joueur…>}
 * et {@code config [clé [valeur]]}.
 */
public final class IntrusCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "intrus.admin";
    private static final List<String> SUBCOMMANDS =
            List.of("start", "stop", "skip", "status", "liste", "verifier", "point", "setup", "tester", "spectateur", "joueur", "force",
                    "setintrus", "config");

    private final ConfigService config;
    private final GameManager game;
    private final Arenas arenas;
    private final SetupManager setupManager;

    public IntrusCommand(ConfigService config, GameManager game) {
        this(config, game, null, null);
    }

    /** {@code arenas} est {@code null} quand le kit de setup n'est pas branché (tests). */
    public IntrusCommand(ConfigService config, GameManager game, Arenas arenas) {
        this(config, game, arenas, null);
    }

    /** {@code setupManager} est {@code null} quand le mode setup n'est pas branché (tests). */
    public IntrusCommand(ConfigService config, GameManager game, Arenas arenas, SetupManager setupManager) {
        this.config = config;
        this.game = game;
        this.arenas = arenas;
        this.setupManager = setupManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            reply(sender, "Tu n'as pas la permission.", MessageKind.ERROR);
            return true;
        }
        if (args.length == 0) {
            reply(sender, "Utilisation : /intrus <" + String.join("|", SUBCOMMANDS) + ">", MessageKind.INFO);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> result(sender, game.start(args.length > 1 && args[1].equalsIgnoreCase("force")));
            case "stop" -> result(sender, game.stop());
            case "skip" -> result(sender, game.skip());
            case "status" -> reply(sender, game.status(), MessageKind.INFO);
            case "liste" -> list(sender);
            case "verifier" -> verify(sender);
            case "point" -> point(sender, args);
            case "setup" -> setup(sender, args);
            case "tester" -> tester(sender, args);
            case "spectateur" -> setSpectator(sender, args, true);
            case "joueur" -> setSpectator(sender, args, false);
            case "force" -> {
                if (args.length < 2) {
                    reply(sender, "Utilisation : /intrus force <épreuve>", MessageKind.INFO);
                } else {
                    result(sender, game.force(args[1]));
                }
            }
            case "setintrus" -> setIntrus(sender, args);
            case "config" -> config(sender, args);
            default -> reply(sender, "Sous-commande inconnue : " + args[0], MessageKind.ERROR);
        }
        return true;
    }

    private void setSpectator(CommandSender sender, String[] args, boolean spectator) {
        if (args.length < 2) {
            reply(sender, "Utilisation : /intrus " + args[0].toLowerCase(Locale.ROOT) + " <joueur>", MessageKind.INFO);
            return;
        }
        // Un joueur déconnecté mais déjà connu du serveur peut aussi changer de statut.
        OfflinePlayer target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(args[1]);
        }
        if (target == null) {
            reply(sender, "Joueur introuvable : " + args[1], MessageKind.ERROR);
            return;
        }
        String name = target.getName() != null ? target.getName() : args[1];
        result(sender, game.setSpectator(target.getUniqueId(), name, spectator));
    }

    /** {@code /intrus liste} : joueurs (vert si le pack de ressources est chargé, rouge sinon, jaune si l'état est inconnu) et spectateurs. */
    private void list(CommandSender sender) {
        GameManager.Listing listing = game.listing();
        sender.sendMessage(Component.text("Joueurs (" + listing.players().size() + ") : ", NamedTextColor.GOLD)
                .append(names(listing.players(), true)));
        sender.sendMessage(Component.text("Spectateurs (" + listing.spectators().size() + ") : ", NamedTextColor.GOLD)
                .append(names(listing.spectators(), false)));
    }

    /** {@code /intrus verifier} : ce qui manque, épreuve par épreuve, avec des lignes cliquables. */
    private void verify(CommandSender sender) {
        if (arenas == null) {
            reply(sender, "Le kit de setup n'est pas actif.", MessageKind.ERROR);
            return;
        }
        List<String> ids = new ArrayList<>();
        ids.add(ArenaDefinitions.COMMUN);
        game.registry().ids().stream()
                .filter(id -> game.registry().get(id).map(e -> !e.debugOnly()).orElse(false))
                .forEach(ids::add);
        int missing = 0;
        for (String id : ids) {
            Arenas.Line line = arenas.line(id);
            if (!line.ok()) {
                missing++;
            }
            sender.sendMessage(Style.chat(
                            line.ok() ? MessageKind.SUCCESS : MessageKind.ERROR, line.title() + " : " + line.detail())
                    .clickEvent(ClickEvent.suggestCommand(line.command()))
                    .hoverEvent(HoverEvent.showText(Component.text("Clique pour préparer : " + line.command()))));
        }
        reply(sender,
                missing == 0 ? "Tout est prêt." : missing + " élément(s) à compléter.",
                missing == 0 ? MessageKind.SUCCESS : MessageKind.INFO);
    }

    /** {@code /intrus point poser|retirer <épreuve> <type>} et {@code /intrus point liste <épreuve>}. */
    private void point(CommandSender sender, String[] args) {
        if (arenas == null) {
            reply(sender, "Le kit de setup n'est pas actif.", MessageKind.ERROR);
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("liste") && args.length >= 3) {
            reply(sender, ArenaDefinitions.title(args[2]) + " : " + arenas.summary(args[2]), MessageKind.INFO);
            reply(sender, "Types : " + Arenas.typeList(args[2]), MessageKind.INFO);
            return;
        }
        if ((action.equals("poser") || action.equals("retirer")) && args.length >= 4) {
            if (!(sender instanceof Player player)) {
                reply(sender, "Il faut être en jeu : le point se pose à ta position.", MessageKind.ERROR);
                return;
            }
            org.bukkit.Location l = player.getLocation();
            Spot here = new Spot(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
            Arenas.Result result = action.equals("poser")
                    ? arenas.place(args[2], args[3], here)
                    : arenas.removeNearest(args[2], args[3], here);
            reply(sender, result.message(), result.ok() ? MessageKind.SUCCESS : MessageKind.ERROR);
            return;
        }
        reply(sender, "Utilisation : /intrus point <poser|retirer> <épreuve> <type> · /intrus point liste <épreuve>",
                MessageKind.INFO);
    }

    /** {@code /intrus setup <épreuve|commun>} entre en mode setup, {@code /intrus setup quitter} en sort. */
    private void setup(CommandSender sender, String[] args) {
        if (setupManager == null) {
            reply(sender, "Le mode setup n'est pas actif.", MessageKind.ERROR);
            return;
        }
        if (!(sender instanceof Player player)) {
            reply(sender, "Il faut être en jeu : le kit se range dans ta barre rapide.", MessageKind.ERROR);
            return;
        }
        if (args.length < 2) {
            reply(sender, "Utilisation : /intrus setup <épreuve|commun> · /intrus setup quitter", MessageKind.INFO);
            return;
        }
        Arenas.Result result = args[1].equalsIgnoreCase("quitter")
                ? setupManager.leave(player.getUniqueId())
                : setupManager.enter(player.getUniqueId(), args[1]);
        reply(sender, result.message(), result.ok() ? MessageKind.SUCCESS : MessageKind.ERROR);
    }

    /** {@code /intrus tester <épreuve> [intrus <joueur>]} : joue cette épreuve seule, intrus imposé au besoin. */
    private void tester(CommandSender sender, String[] args) {
        if (args.length < 2 || (args.length > 2 && !(args.length == 4 && args[2].equalsIgnoreCase("intrus")))) {
            reply(sender, "Utilisation : /intrus tester <épreuve> [intrus <joueur>]", MessageKind.INFO);
            return;
        }
        UUID intrus = null;
        if (args.length == 4) {
            Player target = Bukkit.getPlayerExact(args[3]);
            if (target == null) {
                reply(sender, "Joueur introuvable ou hors ligne : " + args[3], MessageKind.ERROR);
                return;
            }
            intrus = target.getUniqueId();
        }
        result(sender, game.tester(args[1], intrus));
    }

    private Component names(List<UUID> ids, boolean packColors) {
        Component out = Component.empty();
        for (int i = 0; i < ids.size(); i++) {
            Player player = Bukkit.getPlayer(ids.get(i));
            String name = player != null ? player.getName() : ids.get(i).toString();
            TextColor color;
            if (!packColors) {
                color = NamedTextColor.GRAY;
            } else if (game.isResourcePackStatusUnknown(ids.get(i))) {
                color = NamedTextColor.YELLOW; // état du pack inconnu (plugin rechargé)
            } else {
                color = game.hasResourcePack(ids.get(i)) ? NamedTextColor.GREEN : NamedTextColor.RED;
            }
            out = out.append(Component.text(name, color));
            if (i < ids.size() - 1) {
                out = out.append(Component.text(", ", NamedTextColor.GRAY));
            }
        }
        return out;
    }

    private void setIntrus(CommandSender sender, String[] args) {
        if (args.length < 2) {
            reply(sender, "Utilisation : /intrus setintrus <joueur…>", MessageKind.INFO);
            return;
        }
        Set<UUID> chosen = new LinkedHashSet<>();
        for (int i = 1; i < args.length; i++) {
            Player player = Bukkit.getPlayerExact(args[i]);
            if (player == null) {
                reply(sender, "Joueur introuvable : " + args[i], MessageKind.ERROR);
                return;
            }
            chosen.add(player.getUniqueId());
        }
        result(sender, game.setIntrus(chosen));
    }

    private void config(CommandSender sender, String[] args) {
        switch (args.length) {
            case 1 -> config.keys().forEach(key ->
                    reply(sender, key + " = " + config.get(key).orElse("?"), MessageKind.INFO));
            case 2 -> reply(
                    sender,
                    config.get(args[1]).map(v -> args[1] + " = " + v).orElse("Clé inconnue : " + args[1]),
                    config.get(args[1]).isPresent() ? MessageKind.INFO : MessageKind.ERROR);
            default -> {
                // Seule la liste games peut contenir des espaces : ses arguments restants forment la valeur.
                String value = args[1].equals("games")
                        ? String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length))
                        : args[2];
                ConfigService.Result result = config.set(args[1], value);
                reply(sender, result.message(), result.ok() ? MessageKind.SUCCESS : MessageKind.ERROR);
            }
        }
    }

    private static void result(CommandSender sender, GameManager.Result result) {
        reply(sender, result.message(), result.ok() ? MessageKind.SUCCESS : MessageKind.ERROR);
    }

    private static void reply(CommandSender sender, String message, MessageKind kind) {
        sender.sendMessage(Style.chat(kind, message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ADMIN)) {
            return out;
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            SUBCOMMANDS.stream().filter(s -> s.startsWith(typed)).forEach(out::add);
        } else if (args[0].equalsIgnoreCase("config") && args.length == 2) {
            config.keys().stream().filter(k -> k.startsWith(typed)).forEach(out::add);
        } else if (args[0].equalsIgnoreCase("config") && args.length >= 3 && args[1].equalsIgnoreCase("games")) {
            String last = typed.contains(",") ? typed.substring(typed.lastIndexOf(',') + 1) : typed;
            String prefix = typed.substring(0, typed.length() - last.length());
            java.util.stream.Stream.concat(java.util.stream.Stream.of("all"), game.registry().realIds().stream())
                    .filter(id -> id.startsWith(last)).forEach(id -> out.add(prefix + id));
        } else if (args[0].equalsIgnoreCase("force") && args.length == 2) {
            game.registry().ids().stream().filter(id -> id.startsWith(typed)).forEach(out::add);
        } else if (args[0].equalsIgnoreCase("point")) {
            if (args.length == 2) {
                List.of("poser", "retirer", "liste").stream().filter(s -> s.startsWith(typed)).forEach(out::add);
            } else if (args.length == 3) {
                out.add(ArenaDefinitions.COMMUN);
                game.registry().ids().forEach(out::add);
                out.removeIf(s -> !s.startsWith(typed));
            } else if (args.length == 4 && !args[1].equalsIgnoreCase("liste")) {
                ArenaDefinitions.types(args[2]).stream().map(ArenaDefinitions.PointType::id)
                        .filter(s -> s.startsWith(typed)).forEach(out::add);
            }
        } else if (args[0].equalsIgnoreCase("setup") && args.length == 2) {
            out.add("quitter");
            out.add(ArenaDefinitions.COMMUN);
            out.addAll(game.registry().ids());
            out.removeIf(s -> !s.startsWith(typed));
        } else if (args[0].equalsIgnoreCase("tester")) {
            if (args.length == 2) {
                game.registry().ids().stream().filter(id -> id.startsWith(typed)).forEach(out::add);
            } else if (args.length == 3 && "intrus".startsWith(typed)) {
                out.add("intrus");
            } else if (args.length == 4 && args[2].equalsIgnoreCase("intrus")) {
                Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(typed))
                        .forEach(out::add);
            }
        } else if (args[0].equalsIgnoreCase("start") && args.length == 2) {
            if ("force".startsWith(typed)) {
                out.add("force");
            }
        } else if (args[0].equalsIgnoreCase("setintrus")
                || args[0].equalsIgnoreCase("spectateur")
                || args[0].equalsIgnoreCase("joueur")) {
            Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(typed))
                    .forEach(out::add);
        }
        return out;
    }
}
