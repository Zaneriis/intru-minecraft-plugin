package com.intrus.display;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.SoundStop;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** {@link GameDisplay} branché sur Paper : titres, boss bar et sons Adventure, images du pack via la police. */
public final class BukkitDisplay implements GameDisplay {
    /**
     * Catégorie sonore de tous les sons du plugin. On détourne volontairement WEATHER : le pack de
     * ressources la renomme « Effets sonores » / « Sound effects » (lang fr_fr / en_us), et HOSTILE
     * sert à la musique des épreuves (« Musique custom », voir {@link #music}). Ne pas remplacer par MASTER, qui n'est
     * pas réglable séparément. Sans le pack, le slider reste « Météo ». Déployer le nouveau SHA-1
     * du pack en même temps que le plugin.
     */
    private static final Sound.Source SOUND_SOURCE = Sound.Source.WEATHER;


    private static final Key HUD = Key.key(Glyphs.FONT_NAMESPACE, Glyphs.FONT_NAME);
    private static final long BLACK_FADE_TICKS = 10;

    private final Plugin plugin;
    private BossBar bar;
    private final Set<UUID> barViewers = new LinkedHashSet<>();
    private BukkitTask barTask;

    /** Emplacement de la barre rapide où l'objet « prêt » est posé. */
    static final int READY_SLOT = 4;

    private final ReadyItems readyItems;
    /** Ce que le joueur avait dans l'emplacement avant qu'on y pose l'objet « prêt ». */
    private final Map<UUID, ItemStack> replaced = new HashMap<>();
    /** Hauteur du pseudo flottant au-dessus du point d'attache sur la tête (là où s'affichait le pseudo habituel). */
    static final float NAME_HEIGHT = 0.3f;
    /** Hauteur de la croix ou du check : juste au-dessus du pseudo flottant. */
    static final float MARK_HEIGHT = 0.8f;

    /** Pseudo et croix/check d'un joueur, deux textes flottants montés l'un sur l'autre sur lui. */
    private record Indicator(TextDisplay name, TextDisplay mark) {}

    /** Qui voit le contour de qui : accusateur → accusé. */
    private final Map<UUID, UUID> accusations = new HashMap<>();
    private final PrivateGlow privateGlow;

    private final Map<UUID, Indicator> indicators = new HashMap<>();
    private static final String MARK_YES = "intrus_pret_oui";
    private static final String MARK_NO = "intrus_pret_non";
    /** Pseudos qui portent une croix ou un check, pour les retirer même hors ligne. */
    private final Set<String> markedNames = new LinkedHashSet<>();
    /** Équipe qu'avait le joueur avant sa marque (grade, couleur…) : un joueur n'a qu'une équipe, on la lui rend. */
    private final Map<String, String> originalTeams = new HashMap<>();

    public BukkitDisplay(Plugin plugin) {
        this.plugin = plugin;
        this.readyItems = new ReadyItems(plugin);
        this.privateGlow = new PrivateGlow(plugin.getLogger());
        clearScores(); // reste d'une partie interrompue par un crash
    }

    public ReadyItems readyItems() {
        return readyItems;
    }

    private static Duration ticks(long ticks) {
        return Duration.ofMillis(ticks * 50);
    }

    private static void each(Collection<UUID> to, java.util.function.Consumer<Player> action) {
        for (UUID id : to) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                action.accept(player);
            }
        }
    }

    @Override
    public void title(Collection<UUID> to, String title, String subtitle) {
        title(to, MessageKind.INFO, title, subtitle);
    }

    @Override
    public void title(Collection<UUID> to, MessageKind kind, String title, String subtitle) {
        Title t = Title.title(
                Style.title(kind, title),
                Style.subtitle(kind, title, subtitle),
                Title.Times.times(ticks(5), ticks(50), ticks(10)));
        each(to, p -> p.showTitle(t));
    }

    /** Durée d'affichage d'une image de la roue : plus que le plus grand écart entre deux images. */
    static final int WHEEL_STAY_TICKS = 20;

    @Override
    public void wheel(Collection<UUID> to, String left, String center, String right, boolean last) {
        wheel(to, left, center, right, last, null);
    }

    @Override
    public void wheel(Collection<UUID> to, String left, String center, String right, boolean last, String resultName) {
        Component cases = Component.empty()
                .append(image(left))
                .append(Component.text(" "))
                .append(image(center))
                .append(Component.text(" "))
                .append(image(right));
        // Une fois la roue arrêtée, le nom de l'épreuve tirée prend la place de la flèche.
        Component arrow = last && resultName != null
                ? Style.render(MessageKind.RESULT, resultName)
                : Component.text(Glyphs.WHEEL_ARROW).font(HUD);
        // Le titre doit rester affiché au moins jusqu'à l'image suivante (écart max. : WheelAnimation.INTERVALS),
        // sinon la roue disparaît entre deux décalages quand elle ralentit et clignote.
        Title t = Title.title(cases, arrow,
                Title.Times.times(Duration.ZERO, ticks(last ? 60 : WHEEL_STAY_TICKS), Duration.ZERO));
        each(to, p -> p.showTitle(t));
    }

    /** Vignette de l'épreuve dans la police du pack, ou son nom en texte si elle n'en a pas encore. */
    private static Component image(String gameId) {
        Optional<String> glyph = Glyphs.wheel(gameId);
        return glyph.<Component>map(g -> Component.text(g).font(HUD)).orElseGet(() -> Component.text(gameId));
    }

    @Override
    public void black(Collection<UUID> to, boolean on) {
        Component black = Component.text(Glyphs.FADE_BLACK).font(HUD).color(NamedTextColor.WHITE);
        Title t = on
                ? Title.title(black, Component.empty(), Title.Times.times(ticks(BLACK_FADE_TICKS), ticks(1200), Duration.ZERO))
                : Title.title(black, Component.empty(), Title.Times.times(Duration.ZERO, Duration.ZERO, ticks(BLACK_FADE_TICKS)));
        each(to, p -> p.showTitle(t));
    }

    @Override
    public void sound(Collection<UUID> to, String key) {
        Sound sound = Sound.sound(Key.key(key), SOUND_SOURCE, 1f, 1f);
        each(to, p -> p.playSound(sound));
    }

    @Override
    public void music(Collection<UUID> to, String key) {
        Sound sound = Sound.sound(Key.key(key), Sound.Source.HOSTILE, 1f, 1f);
        each(to, p -> p.playSound(sound));
    }

    @Override
    public void clearTitle(Collection<UUID> to) {
        each(to, Player::clearTitle);
    }

    @Override
    public void stopSound(Collection<UUID> to, String key) {
        SoundStop stop = SoundStop.named(Key.key(key));
        each(to, p -> p.stopSound(stop));
    }

    @Override
    public void countdown(Collection<UUID> to, String label, long ticks) {
        countdown(to, MessageKind.COUNTDOWN, label, ticks);
    }

    @Override
    public void countdown(Collection<UUID> to, MessageKind kind, String label, long ticks) {
        clearCountdown();
        bar = BossBar.bossBar(
                Style.render(Style.titleColor(kind), label), 1f, Style.bossColor(kind), BossBar.Overlay.PROGRESS);
        each(to, p -> {
            p.showBossBar(bar);
            barViewers.add(p.getUniqueId());
        });
        long total = Math.max(1, ticks);
        long[] elapsed = {0};
        BossBar current = bar;
        barTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            elapsed[0] += 2;
            long left = Math.max(0, total - elapsed[0]);
            current.progress(left / (float) total);
            current.name(Style.render(Style.titleColor(kind), label)
                    .append(Component.text(" : " + (left + 19) / 20 + " s", NamedTextColor.WHITE)));
            if (left == 0 && barTask != null) {
                barTask.cancel();
            }
        }, 2, 2);
    }

    @Override
    public void clearCountdown() {
        if (barTask != null) {
            barTask.cancel();
            barTask = null;
        }
        if (bar != null) {
            BossBar old = bar;
            each(barViewers, p -> p.hideBossBar(old));
            bar = null;
        }
        barViewers.clear();
    }

    // ------------------------------------------------- système « prêt »

    @Override
    public void ready(Collection<UUID> players, java.util.Set<UUID> ready) {
        each(players, p -> {
            boolean isReady = ready.contains(p.getUniqueId());
            ItemStack current = p.getInventory().getItem(READY_SLOT);
            if (!readyItems.isReadyItem(current)) {
                replaced.putIfAbsent(p.getUniqueId(), current);
            }
            p.getInventory().setItem(READY_SLOT, readyItems.create(isReady));
            p.getInventory().setHeldItemSlot(READY_SLOT);
        });
        marks(players, ready);
    }

    @Override
    public void marks(Collection<UUID> players, Set<UUID> done) {
        Team yes = markTeam(MARK_YES);
        Team no = markTeam(MARK_NO);
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        each(players, p -> {
            String name = p.getName();
            if (markedNames.add(name)) {
                Team previous = board.getEntryTeam(name);
                if (previous != null && !isMarkTeam(previous) && !previous.getName().equals(RED_TEAM)) {
                    originalTeams.put(name, previous.getName());
                }
            }
            boolean isDone = done.contains(p.getUniqueId());
            (isDone ? yes : no).addEntry(name);
            showIndicator(p, isDone);
        });
    }

    @Override
    public void accusations(Map<UUID, UUID> now) {
        // Un accusé qu'on a quitté perd son contour chez cet accusateur.
        accusations.forEach((viewer, target) -> {
            if (!target.equals(now.get(viewer))) {
                glow(viewer, target, false);
            }
        });
        now.forEach((viewer, target) -> glow(viewer, target, true));
        accusations.clear();
        accusations.putAll(now);
    }

    @Override
    public void beams(UUID fromId, Collection<UUID> to) {
        final int duration = 30;
        final int trail = 8;
        List<UUID> targets = List.copyOf(to);
        Particle.DustOptions yellow = new Particle.DustOptions(Color.YELLOW, 1.3f);
        Player origin = Bukkit.getPlayer(fromId);
        if (origin == null) {
            return;
        }
        World world = origin.getWorld();
        double[][] last = {eye(origin)}; // dernière position connue : l'animation finit même si l'intrus se déconnecte
        BukkitTask[] task = new BukkitTask[1];
        int[] tick = {0};
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int step = tick[0]++;
            if (step > duration + trail / 2) {
                task[0].cancel();
                return;
            }
            Player from = Bukkit.getPlayer(fromId);
            if (from != null && from.getWorld().equals(world)) {
                last[0] = eye(from);
            }
            double[] a = last[0];
            for (UUID id : targets) {
                Player target = Bukkit.getPlayer(id);
                if (target == null || !target.getWorld().equals(world)) {
                    continue;
                }
                double[] b = eye(target);
                // La tête du faisceau avance ; derrière elle, une traînée de points le long de l'arc.
                for (int i = 0; i <= trail; i++) {
                    double t = (step - i * 0.5) / duration;
                    if (t < 0 || t > 1) {
                        continue;
                    }
                    double[] p = BeamPath.point(a, b, t);
                    // force : visible de loin, y compris dans une grande arène.
                    world.spawnParticle(Particle.DUST, p[0], p[1], p[2], 1, 0.03, 0.03, 0.03, 0, yellow, true);
                }
            }
        }, 0L, 1L);
    }

    private static double[] eye(Player p) {
        Location l = p.getEyeLocation();
        return new double[] {l.getX(), l.getY(), l.getZ()};
    }

    @Override
    public void clearAccusations() {
        accusations.forEach((viewer, target) -> glow(viewer, target, false));
        accusations.clear();
    }

    private void glow(UUID viewerId, UUID targetId, boolean on) {
        Player viewer = Bukkit.getPlayer(viewerId);
        Player target = Bukkit.getPlayer(targetId);
        if (viewer != null && target != null) {
            privateGlow.set(viewer, target, on);
        }
    }

    @Override
    public void clearMarks() {
        for (UUID id : new LinkedHashSet<>(indicators.keySet())) {
            removeIndicator(id);
        }
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String teamName : List.of(MARK_YES, MARK_NO)) {
            Team team = board.getTeam(teamName);
            if (team != null) {
                markedNames.forEach(team::removeEntry);
            }
        }
        for (String name : markedNames) {
            String original = originalTeams.get(name);
            Team team = original == null ? null : board.getTeam(original);
            if (team != null && board.getEntryTeam(name) == null) {
                team.addEntry(name);
            }
        }
        markedNames.clear();
        originalTeams.clear();
    }

    private static boolean isMarkTeam(Team team) {
        return team.getName().equals(MARK_YES) || team.getName().equals(MARK_NO);
    }

    /**
     * Équipe de marque : sert à cacher le pseudo d'origine (remplacé par le texte flottant) et à garder la trace de
     * qui est marqué.
     */
    private static Team markTeam(String name) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getTeam(name);
        if (team == null) {
            team = board.registerNewTeam(name);
        }
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        team.color(NamedTextColor.YELLOW); // couleur du contour d'accusation (le pseudo d'origine est caché)
        return team;
    }

    /**
     * Pseudo puis croix ou check par-dessus, au-dessus de la tête : deux textes flottants montés sur le joueur et
     * cachés à lui-même. Un échec d'affichage ne doit jamais casser la partie.
     */
    private void showIndicator(Player player, boolean done) {
        try {
            Indicator indicator = indicators.get(player.getUniqueId());
            if (indicator == null || !indicator.name().isValid() || !indicator.mark().isValid()) {
                removeIndicator(player.getUniqueId());
                indicator = new Indicator(
                        floating(player, NAME_HEIGHT, 1f),
                        floating(player, MARK_HEIGHT, 2.5f));
                indicators.put(player.getUniqueId(), indicator);
            }
            indicator.name().text(Component.text(player.getName(), NamedTextColor.WHITE));
            indicator.mark().text(done
                    ? Component.text(Glyphs.MARK_YES).font(HUD).color(NamedTextColor.WHITE)
                    : Component.text(Glyphs.MARK_NO).font(HUD).color(NamedTextColor.WHITE));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Indicateur de pseudo indisponible : " + e);
        }
    }

    private TextDisplay floating(Player player, float height, float scale) {
        TextDisplay display = player.getWorld().spawn(player.getLocation(), TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBackgroundColor(Color.fromARGB(0));
            td.setPersistent(false);
            td.setTransformation(new Transformation(
                    new Vector3f(0f, height, 0f), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
        player.addPassenger(display);
        player.hideEntity(plugin, display);
        return display;
    }

    private void removeIndicator(UUID id) {
        Indicator indicator = indicators.remove(id);
        if (indicator != null) {
            indicator.name().remove();
            indicator.mark().remove();
        }
    }

    @Override
    public void actionBar(Collection<UUID> to, String message) {
        actionBar(to, MessageKind.INFO, message);
    }

    @Override
    public void actionBar(Collection<UUID> to, MessageKind kind, String message) {
        Component text = Style.render(Style.titleColor(kind), message);
        each(to, p -> p.sendActionBar(text));
    }

    @Override
    public void presenter(Collection<UUID> to, PresenterPose pose) {
        Component image = Component.text(Glyphs.presenter(pose)).font(HUD).color(NamedTextColor.WHITE);
        each(to, p -> p.sendActionBar(image));
    }

    @Override
    public void clearPresenter(Collection<UUID> to) {
        each(to, p -> p.sendActionBar(Component.empty()));
    }

    // ---------------------------------------------- points sous les pseudos

    private static final String POINTS_OBJECTIVE = "intrus_points";

    /** L'objectif des points (créé au besoin) sur le tableau principal, où l'équipe rouge est déjà. */
    private Objective pointsObjective() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective objective = board.getObjective(POINTS_OBJECTIVE);
        if (objective == null) {
            objective = board.registerNewObjective(POINTS_OBJECTIVE, Criteria.DUMMY, Component.text("points"));
        }
        return objective;
    }

    /**
     * Écrit les points. Cacher retire l'objectif (et ses valeurs) : la partie rappelle donc toujours {@code scores}
     * avant {@code showScores(true)}. Les joueurs absents du dernier instantané gardent leur ancienne valeur jusqu'à la fin.
     */
    @Override
    public void scores(Map<UUID, Integer> points) {
        Objective objective = pointsObjective();
        points.forEach((id, value) -> {
            String name = Bukkit.getOfflinePlayer(id).getName();
            if (name != null) {
                objective.getScore(name).setScore(value);
            }
        });
    }

    @Override
    public void showScores(boolean on) {
        if (on) {
            pointsObjective().setDisplaySlot(DisplaySlot.BELOW_NAME);
        } else {
            // Retirer l'objectif est le plus sûr pour vider l'emplacement ; scores() le recrée au besoin.
            clearScores();
        }
    }

    @Override
    public void clearScores() {
        if (Bukkit.getScoreboardManager() == null) {
            return;
        }
        Objective objective = Bukkit.getScoreboardManager().getMainScoreboard().getObjective(POINTS_OBJECTIVE);
        if (objective != null) {
            objective.unregister();
        }
    }

    // ---------------------------------------------- révélation de l'intrus

    private static final String RED_TEAM = "intrus_rouge";

    @Override
    public void highlight(Collection<UUID> players, boolean on) {
        Team team = redTeam();
        if (!on) {
            // Hors ligne aussi : sinon un intrus déconnecté resterait dans l'équipe rouge jusqu'à sa prochaine connexion.
            for (UUID id : players) {
                String name = Bukkit.getOfflinePlayer(id).getName();
                if (name != null) {
                    team.removeEntry(name);
                }
            }
        }
        each(players, p -> {
            if (on) {
                team.addEntry(p.getName());
            } else {
                team.removeEntry(p.getName());
            }
            p.setGlowing(on);
        });
    }

    private Team redTeam() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getTeam(RED_TEAM);
        if (team == null) {
            team = board.registerNewTeam(RED_TEAM);
        }
        team.color(NamedTextColor.RED);
        return team;
    }

    /** Filet de sécurité à la connexion : plus de lueur rouge ni d'objet « prêt » oublié (crash, redémarrage). */
    public void restore(Player player) {
        for (String markTeam : List.of(MARK_YES, MARK_NO)) {
            Team mark = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(markTeam);
            if (mark != null) {
                mark.removeEntry(player.getName());
            }
        }
        Team team = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(RED_TEAM);
        if (team != null && team.hasEntry(player.getName())) {
            team.removeEntry(player.getName());
            player.setGlowing(false);
        }
    }

    @Override
    public void clearReady() {
        clearMarks();
        for (UUID id : new LinkedHashSet<>(replaced.keySet())) {
            release(id);
        }
    }

    /** Rend au joueur son emplacement et retire son indicateur (aussi quand il se déconnecte en plein « prêt »). */
    public void release(UUID id) {
        removeIndicator(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null && replaced.containsKey(id)) {
            ItemStack previous = replaced.get(id);
            // L'objet « prêt » est retiré où qu'il soit, puis l'objet d'origine revient : à sa place s'il est
            // libre, sinon dans l'inventaire, et au sol si celui-ci est plein. Il ne se perd jamais.
            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                if (readyItems.isReadyItem(player.getInventory().getItem(slot))) {
                    player.getInventory().setItem(slot, null);
                }
            }
            if (previous != null) {
                if (player.getInventory().getItem(READY_SLOT) == null) {
                    player.getInventory().setItem(READY_SLOT, previous);
                } else {
                    player.getInventory().addItem(previous).values()
                            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                }
            }
        }
        replaced.remove(id);
    }
}
