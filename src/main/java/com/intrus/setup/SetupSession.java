package com.intrus.setup;

import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.ArenaDefinitions.PointType;
import com.intrus.arena.Arenas;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.List;

/**
 * Le mode setup d'un admin pour une arène : le type de point choisi, et la pose ou le retrait des points. Aucun
 * accès à Bukkit : l'inventaire, les marqueurs et la barre d'action sont gérés par la vue.
 */
public final class SetupSession {

    /** Un point déjà posé, avec de quoi l'afficher. */
    public record Marker(String typeId, String label, int number, Spot spot) {}

    private final String gameId;
    private final Arenas arenas;
    private final List<PointType> types;
    private int selected;

    public SetupSession(String gameId, Arenas arenas) {
        this.gameId = gameId;
        this.arenas = arenas;
        this.types = ArenaDefinitions.types(gameId);
    }

    public String gameId() {
        return gameId;
    }

    public String title() {
        return ArenaDefinitions.title(gameId);
    }

    public PointType selectedType() {
        return types.get(selected);
    }

    /** Passe au type suivant ({@code delta} = 1) ou précédent ({@code delta} = -1). */
    public void cycle(int delta) {
        selected = Math.floorMod(selected + delta, types.size());
    }

    public Arenas.Result place(Spot here) {
        return arenas.place(gameId, selectedType().id(), here);
    }

    public Arenas.Result removeNearest(Spot here) {
        return arenas.removeNearest(gameId, selectedType().id(), here);
    }

    /** Tous les points posés de cette arène, tous types confondus. */
    public List<Marker> markers() {
        List<Marker> out = new ArrayList<>();
        for (PointType type : types) {
            List<Spot> spots = arenas.spots(gameId, type.id());
            for (int i = 0; i < spots.size(); i++) {
                out.add(new Marker(type.id(), type.label(), i + 1, spots.get(i)));
            }
        }
        return out;
    }

    /** Ligne de la barre d'action : l'arène, le type choisi et où on en est. */
    public String progress() {
        PointType type = selectedType();
        int placed = arenas.count(gameId, type.id());
        return "Setup « " + title() + " » · " + type.label() + " : " + placed + "/" + type.needed()
                + (arenas.isComplete(gameId) ? " · arène complète ✓" : "");
    }

    /** Ce qui reste à poser, pour le chat. */
    public String summary() {
        return title() + " : " + arenas.summary(gameId);
    }

    /** Ce qui reste à poser, un type de point par ligne (« • Spawn joueur 4/15 »), pour le chat. */
    public String summaryLines() {
        StringBuilder out = new StringBuilder(title());
        for (String part : arenas.summaryParts(gameId)) {
            out.append("\n• ").append(part);
        }
        return out.toString();
    }
}
