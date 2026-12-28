package com.intrus.command;

import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Sounds;
import com.intrus.minigame.couloir.CouloirField;
import com.intrus.minigame.couloir.CouloirRules;
import com.intrus.minigame.couloir.CouloirRules.Animation;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * TEMPORAIRE : /couloirtest, pour tester à la main les animations et interactions du Couloir des portes, hors partie.
 *
 * <p>Pour le retirer : supprimer ce fichier, l'entrée {@code couloirtest} de {@code plugin.yml} et le bloc
 * « TEMPORAIRE : /couloirtest » de {@code IntrusPlugin}.
 */
public final class CouloirTestCommand implements CommandExecutor, TabCompleter {

    private static final String[] SUBS = {"setup", "anim", "indice", "fissure", "effondrement", "course", "arrivee", "spectateur", "fin", "aide"};
    private static final long GAP_TICKS = 25;

    private final Plugin plugin;
    private final CouloirField field;
    private final GameDisplay display;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private boolean ready;
    private int rows;
    private Location origin;
    private UUID runner;
    private boolean animating;

    public CouloirTestCommand(Plugin plugin, CouloirField field, GameDisplay display) {
        this.plugin = plugin;
        this.field = field;
        this.display = display;
    }

    private static void say(CommandSender to, String message) {
        to.sendMessage("§6[couloirtest] §f" + message);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("intrus.admin")) {
            say(sender, "§cRéservé aux admins.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            say(sender, "À lancer en jeu.");
            return true;
        }
        String sub = args.length == 0 ? "aide" : args[0].toLowerCase(Locale.ROOT);
        if (!sub.equals("aide") && !sub.equals("setup") && !sub.equals("fin") && !ready) {
            say(player, "§cLance d'abord §f/couloirtest setup§c.");
            return true;
        }
        switch (sub) {
            case "setup" -> setup(player, args);
            case "anim" -> anim(player, args);
            case "indice" -> indice(player, args);
            case "fissure" -> fissure(player, args);
            case "effondrement" -> effondrement(player, args);
            case "course" -> course(player, args);
            case "arrivee" -> arrive(player);
            case "spectateur" -> {
                field.spectate(player.getUniqueId());
                say(player, "Téléporté au point spectateur. §f/couloirtest fin§r te ramène.");
            }
            case "fin" -> fin(player);
            default -> help(player);
        }
        return true;
    }

    private void help(Player p) {
        say(p, "TEMPORAIRE, hors partie. Commence par §fsetup [rangées]§r, finis par §ffin§r (remet tout à neuf).");
        say(p, "§fanim <nom|tout>§r : mort (piston, golem, thunder, trapdoor, anvil, rocket, fangs, chicken, explosion) puis titre « Éliminé ». Joué là où tu te tiens, tu es ramené ensuite.");
        say(p, "§findice <rangée> <porte 1-3> <bonne|piegee>§r : le contour de l'intrus (pour toi).");
        say(p, "§ffissure <section>§r / §feffondrement <section|tout>§r : fissures puis sol qui disparaît (sections à partir de 1).");
        say(p, "§fcourse [rapide|normal]§r : speed puis « Arrivé ! » + feu d'artifice dans la zone d'arrivée. §farrivee§r le déclenche tout de suite.");
        say(p, "§fspectateur§r : point spectateur. §ffin§r : nettoie et te ramène.");
    }

    private void setup(Player p, String[] args) {
        Integer requested = null;
        if (args.length > 1) {
            try {
                requested = Math.max(1, Integer.parseInt(args[1]));
            } catch (NumberFormatException e) {
                say(p, "§cNombre de rangées invalide.");
                return;
            }
        }
        cancelTasks();
        if (ready) {
            field.cleanup();
            ready = false;
        }
        int wanted = field.availableRows();
        if (wanted <= 0) {
            say(p, "§cAucune rangée utilisable. Vérifie §f/intrus verifier§c.");
            return;
        }
        if (requested != null) {
            wanted = Math.min(wanted, requested);
        }
        field.prepare(List.of(p.getUniqueId()));
        rows = field.setup(wanted);
        ready = rows > 0;
        origin = null;
        say(p, ready ? "Arène prête : " + rows + " rangée(s) jouée(s), les autres masquées. Tu es protégé. §f/couloirtest aide§r." : "§cArène introuvable.");
    }

    private void cancelTasks() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        runner = null;
        animating = false;
    }

    private void later(long ticks, Runnable task) {
        tasks.add(Bukkit.getScheduler().runTaskLater(plugin, task, ticks));
    }

    // ------------------------------------------------------------ éliminations

    private void anim(Player p, String[] args) {
        if (args.length < 2) {
            say(p, "§cUsage : /couloirtest anim <nom|tout>");
            return;
        }
        List<Animation> list = new ArrayList<>();
        if (args[1].equalsIgnoreCase("tout")) {
            list.addAll(List.of(Animation.values()));
        } else {
            try {
                list.add(Animation.valueOf(args[1].toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                say(p, "§cAnimation inconnue : " + args[1]);
                return;
            }
        }
        if (animating) {
            // Une animation tourne (ou le retour n'a pas eu lieu) : on l'arrête et on garde le point de départ d'origine.
            cancelTasks();
            field.endElimination(p.getUniqueId());
            p.teleport(origin);
        } else {
            origin = p.getLocation().clone();
        }
        animating = true;
        long at = 0;
        for (Animation a : list) {
            later(at, () -> play(p, a));
            at += CouloirRules.ELIMINATION_TICKS + GAP_TICKS + 20;
        }
        later(at - 20, () -> animating = false);
        say(p, list.size() + " animation(s). Reste où tu es, tu seras ramené à chaque fois.");
    }

    private void play(Player p, Animation a) {
        if (!p.isOnline()) {
            return;
        }
        UUID id = p.getUniqueId();
        p.teleport(origin);
        say(p, "§e" + a.name().toLowerCase(Locale.ROOT) + "§f : " + a.subtitle());
        field.startElimination(id, a);
        later(CouloirRules.ELIMINATION_TICKS, () -> {
            field.endElimination(id);
            display.title(List.of(id), MessageKind.LOSS, "Éliminé", a.subtitle());
            later(GAP_TICKS, () -> p.teleport(origin));
        });
    }

    // ------------------------------------------------------------------ l'intrus

    private void indice(Player p, String[] args) {
        if (args.length < 4) {
            say(p, "§cUsage : /couloirtest indice <rangée> <porte 1-3> <bonne|piegee>");
            return;
        }
        try {
            int row = Integer.parseInt(args[1]);
            int door = Integer.parseInt(args[2]) - 1;
            if (row < 1 || row > rows || door < 0 || door >= CouloirRules.DOORS_PER_ROW) {
                say(p, "§cRangée de 1 à " + rows + ", porte de 1 à " + CouloirRules.DOORS_PER_ROW + ".");
                return;
            }
            boolean good = args[3].toLowerCase(Locale.ROOT).startsWith("b");
            field.unreveal(p.getUniqueId());
            field.reveal(p.getUniqueId(), row, door, good);
            say(p, "Contour " + (good ? "vert" : "rouge") + " sur la porte " + (door + 1) + " de la rangée " + row + ".");
        } catch (NumberFormatException e) {
            say(p, "§cNombres invalides.");
        }
    }

    // ------------------------------------------------------------------ sol

    private int section(Player p, String arg) {
        try {
            int s = Integer.parseInt(arg);
            if (s >= 1 && s <= rows) {
                return s - 1;
            }
        } catch (NumberFormatException ignored) {
            // message ci-dessous
        }
        say(p, "§cSection de 1 à " + rows + ".");
        return -1;
    }

    private void fissure(Player p, String[] args) {
        if (args.length < 2) {
            say(p, "§cUsage : /couloirtest fissure <section>");
            return;
        }
        int s = section(p, args[1]);
        if (s >= 0) {
            field.crack(s);
            display.sound(List.of(p.getUniqueId()), Sounds.COULOIR_CRACK);
        }
    }

    private void effondrement(Player p, String[] args) {
        if (args.length < 2) {
            say(p, "§cUsage : /couloirtest effondrement <section|tout>");
            return;
        }
        List<Integer> sections = new ArrayList<>();
        if (args[1].equalsIgnoreCase("tout")) {
            for (int s = 0; s < rows; s++) {
                sections.add(s);
            }
        } else {
            int s = section(p, args[1]);
            if (s < 0) {
                return;
            }
            sections.add(s);
        }
        UUID id = p.getUniqueId();
        long at = 0;
        for (int s : sections) {
            for (long before = CouloirRules.CRACK_TICKS; before > 0; before -= CouloirRules.CRACK_STEP_TICKS) {
                later(at + CouloirRules.CRACK_TICKS - before, () -> {
                    field.crack(s);
                    display.sound(List.of(id), Sounds.COULOIR_CRACK);
                });
            }
            later(at + CouloirRules.CRACK_TICKS, () -> {
                field.collapse(s);
                display.sound(List.of(id), Sounds.COULOIR_COLLAPSE);
            });
            at += CouloirRules.CRACK_TICKS + 20;
        }
        say(p, "Effondrement lancé. Le sol revient avec §f/couloirtest fin§r (ou un nouveau setup).");
    }

    // ------------------------------------------------------------------ arrivée

    private void course(Player p, String[] args) {
        boolean fast = args.length < 2 || !args[1].toLowerCase(Locale.ROOT).startsWith("n");
        runner = p.getUniqueId();
        field.startRun(runner, fast);
        say(p, "Course " + (fast ? "avec speed 2" : "sans speed") + " : va dans la zone d'arrivée.");
        poll(p);
    }

    private void poll(Player p) {
        later(CouloirRules.POLL_TICKS, () -> {
            if (runner == null || !p.isOnline()) {
                return;
            }
            if (field.inArrival(runner)) {
                arrive(p);
            } else {
                poll(p);
            }
        });
    }

    private void arrive(Player p) {
        UUID id = p.getUniqueId();
        runner = null;
        field.arrive(id);
        display.title(List.of(id), MessageKind.SUCCESS, "Arrivé !", CouloirRules.ordinal(1));
    }

    // ---------------------------------------------------------------------- fin

    private void fin(Player p) {
        cancelTasks();
        UUID id = p.getUniqueId();
        field.release(id);
        field.cleanup();
        ready = false;
        if (origin != null) {
            p.teleport(origin);
        }
        say(p, "Arène remise à neuf.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of(SUBS));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("anim")) {
            for (Animation a : Animation.values()) {
                out.add(a.name().toLowerCase(Locale.ROOT));
            }
            out.add("tout");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("effondrement")) {
            out.add("tout");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("course")) {
            out.addAll(List.of("rapide", "normal"));
        } else if (args.length == 4 && args[0].equalsIgnoreCase("indice")) {
            out.addAll(List.of("bonne", "piegee"));
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.startsWith(prefix));
        return out;
    }
}
