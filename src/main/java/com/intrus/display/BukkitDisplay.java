package com.intrus.display;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** {@link GameDisplay} branché sur Paper : titres, boss bar et sons Adventure, images du pack via la police. */
public final class BukkitDisplay implements GameDisplay {

    private static final Key HUD = Key.key(Glyphs.FONT_NAMESPACE, Glyphs.FONT_NAME);
    private static final long BLACK_FADE_TICKS = 10;

    private final Plugin plugin;
    private BossBar bar;
    private final Set<UUID> barViewers = new LinkedHashSet<>();
    private BukkitTask barTask;

    public BukkitDisplay(Plugin plugin) {
        this.plugin = plugin;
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
        Title t = Title.title(
                Component.text(title), Component.text(subtitle), Title.Times.times(ticks(5), ticks(50), ticks(10)));
        each(to, p -> p.showTitle(t));
    }

    @Override
    public void wheel(Collection<UUID> to, String left, String center, String right, boolean last) {
        Component cases = Component.empty()
                .append(image(left))
                .append(Component.text(" "))
                .append(image(center))
                .append(Component.text(" "))
                .append(image(right));
        Component arrow = Component.text(Glyphs.WHEEL_ARROW).font(HUD);
        Title t = Title.title(cases, arrow, Title.Times.times(Duration.ZERO, ticks(last ? 40 : 6), Duration.ZERO));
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
        Sound sound = Sound.sound(Key.key(key), Sound.Source.MASTER, 1f, 1f);
        each(to, p -> p.playSound(sound));
    }

    @Override
    public void countdown(Collection<UUID> to, String label, long ticks) {
        clearCountdown();
        bar = BossBar.bossBar(Component.text(label), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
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
            current.name(Component.text(label + " : " + (left + 19) / 20 + " s"));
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
}
