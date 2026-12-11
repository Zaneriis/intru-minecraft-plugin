package com.intrus.display;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * La charte graphique en code : transforme un texte et un {@link MessageKind} en composant coloré.
 *
 * <p>Dans un texte, un pseudo est entouré de {@link #name(String)} (bleu clair, gras) et un nom d'épreuve de
 * {@link #game(String)} (jaune). Ces repères sont de simples caractères privés : le reste du jeu continue de
 * manipuler des chaînes, et seul l'affichage les transforme en couleurs ({@link #strip(String)} les retire).
 */
public final class Style {

    private static final char NAME = '';
    private static final char GAME = '';
    private static final char END = '';

    /** Couleur des pseudos, toujours en gras. */
    public static final TextColor PLAYER = NamedTextColor.AQUA;
    /** Couleur des noms d'épreuve. */
    public static final TextColor GAME_NAME = NamedTextColor.YELLOW;

    private Style() {}

    /** Repère un pseudo dans un texte à afficher. */
    public static String name(String playerName) {
        return NAME + playerName + END;
    }

    /** Repère un nom d'épreuve dans un texte à afficher. */
    public static String game(String gameName) {
        return GAME + gameName + END;
    }

    /** Le texte sans les repères de couleur : pour les journaux et la comparaison. */
    public static String strip(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c != NAME && c != GAME && c != END) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Le corps d'un message : texte en couleur du type, pseudos et épreuves mis en valeur. */
    public static Component render(MessageKind kind, String text) {
        return render(kind.color(), text);
    }

    /** Comme {@link #render(MessageKind, String)} avec une couleur de base donnée (sous-titres par exemple). */
    public static Component render(TextColor base, String text) {
        TextComponent.Builder out = Component.text();
        StringBuilder buffer = new StringBuilder();
        char mode = 0;
        for (char c : text.toCharArray()) {
            if (c == NAME || c == GAME) {
                flush(out, buffer, mode, base);
                mode = c;
            } else if (c == END) {
                flush(out, buffer, mode, base);
                mode = 0;
            } else {
                buffer.append(c);
            }
        }
        flush(out, buffer, mode, base);
        return out.build();
    }

    private static void flush(TextComponent.Builder out, StringBuilder buffer, char mode, TextColor base) {
        if (buffer.length() == 0) {
            return;
        }
        String s = buffer.toString();
        buffer.setLength(0);
        out.append(switch (mode) {
            case NAME -> Component.text(s, PLAYER, TextDecoration.BOLD);
            case GAME -> Component.text(s, GAME_NAME);
            default -> Component.text(s, base);
        });
    }

    /** Une ligne de chat : {@code [Intrus]} en or gras, symbole, puis le texte (sans préfixe pour un classement). */
    public static Component chat(MessageKind kind, String text) {
        if (kind == MessageKind.PRESENTER_FIRST) {
            return presenterFirst(text);
        }
        TextComponent.Builder line = Component.text();
        if (kind.prefixed()) {
            line.append(Component.text("[Intrus] ", NamedTextColor.GOLD, TextDecoration.BOLD));
        } else {
            line.append(Component.text("  "));
        }
        if (!kind.symbol().isEmpty()) {
            line.append(Component.text(kind.symbol() + " ", kind.color()));
        }
        // Un texte sur plusieurs lignes : chaque ligne suivante est légèrement décalée pour rester lisible.
        String[] rows = text.split("\n", -1);
        line.append(render(kind, rows[0]));
        for (int i = 1; i < rows.length; i++) {
            line.append(Component.newline()).append(Component.text("  ")).append(render(kind, rows[i]));
        }
        Component built = line.build();
        return kind == MessageKind.PRESENTER_NEXT ? built.decorate(TextDecoration.ITALIC) : built;
    }

    private static final String PRESENTER_LABEL = "Présentateur : ";

    /** « Présentateur : » en bleu cyan, puis la phrase en blanc et en italique. */
    private static Component presenterFirst(String text) {
        String spoken = text.startsWith(PRESENTER_LABEL) ? text.substring(PRESENTER_LABEL.length()) : text;
        return Component.text()
                .append(Component.text("[Intrus] ", NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text(PRESENTER_LABEL, MessageKind.PRESENTER_FIRST.color()))
                .append(Component.text(spoken, NamedTextColor.WHITE, TextDecoration.ITALIC))
                .build();
    }

    /** Couleur d'un titre ou d'une barre d'action : l'information neutre reste blanche pour bien se lire. */
    public static TextColor titleColor(MessageKind kind) {
        return kind == MessageKind.INFO ? NamedTextColor.WHITE : kind.color();
    }

    /** Titre : couleur du type. */
    public static Component title(MessageKind kind, String text) {
        return render(titleColor(kind), text);
    }

    /** Sous-titre : gris, sauf quand il n'y a pas de titre, où il prend la couleur du type. */
    public static Component subtitle(MessageKind kind, String title, String text) {
        return render(title.isEmpty() ? titleColor(kind) : NamedTextColor.GRAY, text);
    }

    /** Couleur de la boss bar d'un type (le pack redessine la rose et la verte). */
    public static BossBar.Color bossColor(MessageKind kind) {
        return switch (kind) {
            case VOTE -> BossBar.Color.PINK;
            case SUCCESS -> BossBar.Color.GREEN;
            case ERROR, ALERT, LOSS, ROLE -> BossBar.Color.RED;
            default -> BossBar.Color.YELLOW;
        };
    }
}
