package com.intrus.minigame.couloir;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import com.intrus.minigame.bonbloc.Region;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ce que l'admin a posé pour Le couloir des portes, lu et vérifié sans toucher au monde : pour chaque rangée, trois
 * portes et le sol de la section qui la précède. Une rangée est utilisable quand ses portes et son sol sont posés en
 * entier et que toutes les rangées avant elle le sont aussi.
 */
public final class CouloirLayout {

    private CouloirLayout() {}

    /** Le sol de l'ensemble des sections ne doit pas dépasser ce nombre de blocs (copie et effondrement sur le thread principal). */
    public static final long MAX_CELLS = 500_000;

    public record Row(int number, List<Region> doors, Region section, Optional<Spot> panel) {}

    public record Layout(List<Row> rows, Region arrival, double standY) {}

    private static boolean complete(Arenas arenas, int row) {
        return doors(arenas, row).size() >= CouloirRules.DOORS_PER_ROW
                && arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirSection(row)) >= 2;
    }

    /** Nombre de rangées utilisables : la suite de rangées complètes qui commence à la première. */
    public static int usableRows(Arenas arenas) {
        int n = 0;
        while (n < ArenaDefinitions.COULOIR_ROWS && complete(arenas, n + 1)) {
            n++;
        }
        return n;
    }

    /**
     * Ce qui cloche dans les décors facultatifs : jamais bloquant, le décor concerné est simplement ignoré au lancement.
     * Dit par {@code /intrus verifier} sans empêcher de jouer.
     */
    public static List<String> warnings(Arenas arenas) {
        List<String> warnings = new ArrayList<>();
        for (int row = 1; row <= ArenaDefinitions.COULOIR_ROWS; row++) {
            String label = "Rangée " + row;
            int corners = arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(row));
            if (corners == 1) {
                warnings.add(label + " : un seul coin de décor posé, le décor est ignoré.");
            } else if (corners >= 2) {
                Optional<Region> decor = decor(arenas, row);
                if (decor.isEmpty()) {
                    warnings.add(label + " : les deux coins du décor ne sont pas dans le même monde, le décor est ignoré.");
                } else if (decor.get().cells() > MAX_CELLS) {
                    warnings.add(label + " : décor trop grand (" + decor.get().cells() + " blocs, maximum " + MAX_CELLS + "), il est ignoré.");
                }
            }
        }
        return warnings;
    }

    /** Ce qui empêche de jouer, parmi ce qui est déjà posé (ce qui manque encore est dit par le résumé des points). */
    public static List<String> issues(Arenas arenas) {
        List<String> issues = new ArrayList<>();
        long cells = 0;
        for (int row = 1; row <= ArenaDefinitions.COULOIR_ROWS; row++) {
            String label = "Rangée " + row;
            int doors = doors(arenas, row).size();
            int doorCorners = 0;
            for (int d = 1; d <= ArenaDefinitions.COULOIR_DOORS; d++) {
                doorCorners += arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDoor(row, d));
            }
            int corners = arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirSection(row));
            if (row > ArenaDefinitions.COULOIR_REQUIRED_ROWS && doorCorners == 0 && corners == 0
                    && arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirLegacyDoor(row)) == 0) {
                continue;
            }
            for (int d = 1; d <= ArenaDefinitions.COULOIR_DOORS; d++) {
                int n = arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDoor(row, d));
                if (n == 1) {
                    issues.add(label + " : porte " + d + " : un seul coin posé, il en faut deux.");
                } else if (n >= 2 && door(arenas, row, d).isEmpty()) {
                    issues.add(label + " : porte " + d + " : les deux coins ne sont pas dans le même monde.");
                }
            }
            if (arenas.count(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirLegacyDoor(row)) > 0) {
                issues.add(label + " : anciennes portes (un seul point) ignorées : repose chaque porte avec ses deux coins.");
            }
            if (doorCorners > 0 && doors < CouloirRules.DOORS_PER_ROW) {
                issues.add(label + " : " + doors + "/" + CouloirRules.DOORS_PER_ROW + " portes posées en entier, la rangée est ignorée.");
            }
            if (corners == 1) {
                issues.add("Section " + row + " : un seul coin posé, il en faut deux.");
            }
            List<Region> zones = doors(arenas, row);
            for (int i = 0; i < zones.size(); i++) {
                for (int j = i + 1; j < zones.size(); j++) {
                    if (zones.get(i).intersects(zones.get(j))) {
                        issues.add(label + " : les portes se chevauchent.");
                    }
                }
            }
            Optional<Region> section = section(arenas, row);
            if (corners >= 2 && section.isEmpty()) {
                issues.add("Section " + row + " : les deux coins ne sont pas dans le même monde.");
            } else if (section.isPresent()) {
                cells += section.get().cells();
            }
        }
        if (cells > MAX_CELLS) {
            issues.add("Sol des sections trop grand : " + cells + " blocs (maximum " + MAX_CELLS + ").");
        }
        List<Spot> arrival = arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.COULOIR_ARRIVEE);
        if (arrival.size() == 1) {
            issues.add("Arrivée : un seul coin posé, il en faut deux.");
        } else if (arrival.size() >= 2 && arrivalZone(arrival).isEmpty()) {
            issues.add("Arrivée : les deux coins ne sont pas dans le même monde.");
        } else if (arrival.size() >= 2 && Math.floor(arrival.get(0).y()) != Math.floor(arrival.get(1).y())) {
            issues.add("Arrivée : les deux coins sont à des hauteurs différentes, les joueurs apparaîtront à la hauteur du plus haut (pose une zone plate).");
        }
        int usable = usableRows(arenas);
        for (int row = usable + 2; row <= ArenaDefinitions.COULOIR_ROWS; row++) {
            if (complete(arenas, row)) {
                issues.add("Rangée " + row + " : posée, mais la rangée " + (usable + 1) + " est incomplète : elle ne servira pas.");
                break;
            }
        }
        return issues;
    }

    /** La porte {@code door} de la rangée {@code row} : deux coins posés dans le même monde, s'ils le sont. */
    static Optional<Region> door(Arenas arenas, int row, int door) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDoor(row, door));
        if (corners.size() < 2 || !corners.get(0).world().equals(corners.get(1).world())) {
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    /** Les portes de la rangée {@code row} posées en entier, dans l'ordre (porte 1, 2, 3). */
    static List<Region> doors(Arenas arenas, int row) {
        List<Region> doors = new ArrayList<>();
        for (int d = 1; d <= ArenaDefinitions.COULOIR_DOORS; d++) {
            door(arenas, row, d).ifPresent(doors::add);
        }
        return doors;
    }

    /** Le décor de la rangée {@code row} (deux coins posés dans le même monde), s'il est posé. */
    public static Optional<Region> decor(Arenas arenas, int row) {
        return decorOrTooBig(arenas, row).filter(r -> r.cells() <= MAX_CELLS);
    }

    private static Optional<Region> decorOrTooBig(Arenas arenas, int row) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirDecor(row));
        if (corners.size() < 2 || !corners.get(0).world().equals(corners.get(1).world())) {
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    private static Optional<Region> section(Arenas arenas, int row) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirSection(row));
        if (corners.size() < 2 || !corners.get(0).world().equals(corners.get(1).world())) {
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    /** La zone d'arrivée : deux coins posés dans le même monde. */
    static Optional<Region> arrivalZone(List<Spot> corners) {
        if (corners.size() < 2 || !corners.get(0).world().equals(corners.get(1).world())) {
            return Optional.empty();
        }
        return Optional.of(Region.of(corners.get(0), corners.get(1)));
    }

    /** L'arrivée est-elle posée et utilisable (deux coins, même monde) ? */
    public static boolean arrivalReady(Arenas arenas) {
        return arrivalZone(arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.COULOIR_ARRIVEE)).isPresent();
    }

    /** L'arène prête à jouer pour au plus {@code maxRows} rangées, ou vide si rien n'est jouable. */
    public static Optional<Layout> read(Arenas arenas, int maxRows) {
        List<Spot> corners = arenas.spots(ArenaDefinitions.COULOIR, ArenaDefinitions.COULOIR_ARRIVEE);
        Optional<Region> arrival = arrivalZone(corners);
        int usable = Math.min(maxRows, usableRows(arenas));
        if (arrival.isEmpty() || usable <= 0) {
            return Optional.empty();
        }
        List<Row> rows = new ArrayList<>();
        for (int row = 1; row <= usable; row++) {
            Optional<Region> section = section(arenas, row);
            if (section.isEmpty()) {
                return Optional.empty();
            }
            rows.add(new Row(row, doors(arenas, row), section.get(),
                    arenas.first(ArenaDefinitions.COULOIR, ArenaDefinitions.couloirPanel(row))));
        }
        double standY = corners.stream().mapToDouble(Spot::y).max().orElse(arrival.get().maxY() + 1);
        return Optional.of(new Layout(rows, arrival.get(), standY));
    }
}
