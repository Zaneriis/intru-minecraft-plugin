package com.intrus.minigame.trouvebloc;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Les rangées de Trouve ton bloc, lues dans les points posés : le premier et le dernier bloc donnent le sens et la
 * longueur (jusqu'à 15 blocs, alignés sur un axe, à la même hauteur) ; la place est où se tient le joueur actif.
 */
public final class TrouveBlocLayout {

    private TrouveBlocLayout() {}

    public static final int MAX_BLOCKS = 15;

    /** Coordonnées entières d'un bloc. */
    public record Pos(int x, int y, int z) {}

    /** Une rangée valide : son monde, ses blocs dans l'ordre et la place du joueur actif. */
    public record Row(String world, List<Pos> blocks, Spot place) {}

    private static Pos blockOf(Spot spot) {
        return new Pos((int) Math.floor(spot.x()), (int) Math.floor(spot.y()) - 1, (int) Math.floor(spot.z()));
    }

    /** Les blocs de la rangée de {@code first} à {@code last}, ou vide si les deux points ne forment pas une rangée droite. */
    public static Optional<List<Pos>> blocks(Spot first, Spot last) {
        if (!first.world().equals(last.world())) {
            return Optional.empty();
        }
        Pos a = blockOf(first);
        Pos b = blockOf(last);
        if (a.y() != b.y() || a.equals(b) || (a.x() != b.x() && a.z() != b.z())) {
            return Optional.empty();
        }
        int dx = Integer.signum(b.x() - a.x());
        int dz = Integer.signum(b.z() - a.z());
        int length = Math.min(MAX_BLOCKS, Math.abs(b.x() - a.x()) + Math.abs(b.z() - a.z()) + 1);
        List<Pos> out = new ArrayList<>();
        for (int i = 0; i < length; i++) {
            out.add(new Pos(a.x() + dx * i, a.y(), a.z() + dz * i));
        }
        return Optional.of(out);
    }

    /**
     * Écart entre deux blocs en jeu : 2 (un bloc d'air entre chaque) quand la rangée est assez longue pour
     * {@code players} blocs ainsi espacés, sinon 1 (côte à côte).
     */
    public static int stride(int length, int players) {
        return players >= 1 && 2 * players - 1 <= length ? 2 : 1;
    }

    /**
     * Position du premier bloc utilisé dans une rangée de {@code length} blocs quand {@code players} blocs sont en jeu :
     * on prend ceux du centre, espacés de {@link #stride} (4 sur 15 : les positions 4, 6, 8 et 10, comptées à partir de 0).
     * Avec un nombre impair de blocs en trop, le décalage est arrondi vers le premier bloc.
     */
    public static int centerOffset(int length, int players) {
        int span = (Math.max(1, players) - 1) * stride(length, players) + 1;
        return Math.max(0, (length - span) / 2);
    }

    private static int placed(Arenas arenas, int row) {
        int count = 0;
        for (String type : new String[] {ArenaDefinitions.rowStart(row), ArenaDefinitions.rowEnd(row), ArenaDefinitions.rowPlace(row)}) {
            count += arenas.count(ArenaDefinitions.TROUVE_BLOC, type) > 0 ? 1 : 0;
        }
        return count;
    }

    /** La rangée {@code row} (à partir de 1), si ses trois points sont posés et forment une rangée valide. */
    public static Optional<Row> row(Arenas arenas, int row) {
        Optional<Spot> first = arenas.first(ArenaDefinitions.TROUVE_BLOC, ArenaDefinitions.rowStart(row));
        Optional<Spot> last = arenas.first(ArenaDefinitions.TROUVE_BLOC, ArenaDefinitions.rowEnd(row));
        Optional<Spot> place = arenas.first(ArenaDefinitions.TROUVE_BLOC, ArenaDefinitions.rowPlace(row));
        if (first.isEmpty() || last.isEmpty() || place.isEmpty()) {
            return Optional.empty();
        }
        return blocks(first.get(), last.get()).map(blocks -> new Row(first.get().world(), blocks, place.get()));
    }

    /** Les rangées utilisables à la suite depuis la première : on s'arrête à la première qui manque ou est invalide. */
    public static List<Row> rows(Arenas arenas) {
        List<Row> out = new ArrayList<>();
        for (int r = 1; r <= ArenaDefinitions.TROUVE_BLOC_ROWS; r++) {
            Optional<Row> row = row(arenas, r);
            if (row.isEmpty()) {
                break;
            }
            out.add(row.get());
        }
        return out;
    }

    /** Ce qui est posé mais ne convient pas : rangée à moitié posée, ou premier et dernier blocs mal alignés. */
    public static List<String> issues(Arenas arenas) {
        List<String> out = new ArrayList<>();
        for (int r = 1; r <= ArenaDefinitions.TROUVE_BLOC_ROWS; r++) {
            int placed = placed(arenas, r);
            if (placed == 0) {
                continue;
            }
            if (placed < 3) {
                // Les rangées obligatoires manquantes sont déjà listées par le décompte des points.
                if (r > ArenaDefinitions.TROUVE_BLOC_REQUIRED_ROWS) {
                    out.add("Rangée " + r + " : posée à moitié (premier bloc, dernier bloc et place), elle sera ignorée.");
                }
                continue;
            }
            if (row(arenas, r).isEmpty()) {
                out.add("Rangée " + r + " : le premier et le dernier bloc doivent être sur une même ligne droite, à la même hauteur, et différents.");
            }
        }
        return out;
    }
}
