package com.intrus.arena;

import com.intrus.arena.ArenaDefinitions.PointType;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Les arènes posées par l'admin : chargement paresseux, enregistrement à chaque changement, vérifications. */
public final class Arenas {

    public record Result(boolean ok, String message) {}

    /** Une ligne de {@code /intrus verifier} : {@code command} est ce que l'admin tape pour compléter. */
    public record Line(String gameId, String title, boolean ok, String detail, String command) {}

    private final File dir;
    private final Map<String, ArenaData> cache = new HashMap<>();

    public Arenas(File dir) {
        this.dir = dir;
    }

    private ArenaData data(String gameId) {
        return cache.computeIfAbsent(gameId, id -> ArenaStore.load(dir, id));
    }

    public List<Spot> spots(String gameId, String type) {
        return data(gameId).spots(type);
    }

    public Optional<Spot> first(String gameId, String type) {
        return spots(gameId, type).stream().findFirst();
    }

    public int count(String gameId, String type) {
        return data(gameId).count(type);
    }

    public Result place(String gameId, String typeId, Spot spot) {
        Optional<PointType> type = ArenaDefinitions.type(gameId, typeId);
        if (type.isEmpty()) {
            return new Result(false, "Type de point inconnu pour « " + gameId + " » : " + typeId + " (" + typeList(gameId) + ").");
        }
        ArenaData data = data(gameId);
        if (data.count(typeId) >= type.get().needed()) {
            return new Result(false, type.get().label() + " : déjà " + data.count(typeId) + "/" + type.get().needed()
                    + " posés (retire-en un avec /intrus point retirer).");
        }
        data.add(typeId, spot);
        return save(gameId, type.get().label() + " posé : " + data.count(typeId) + "/" + type.get().needed() + ".");
    }

    public Result removeNearest(String gameId, String typeId, Spot near) {
        Optional<PointType> type = ArenaDefinitions.type(gameId, typeId);
        if (type.isEmpty()) {
            return new Result(false, "Type de point inconnu pour « " + gameId + " » : " + typeId + " (" + typeList(gameId) + ").");
        }
        ArenaData data = data(gameId);
        if (data.removeNearest(typeId, near).isEmpty()) {
            return new Result(false, "Aucun point « " + type.get().label() + " » à retirer.");
        }
        return save(gameId, type.get().label() + " retiré : " + data.count(typeId) + "/" + type.get().needed() + ".");
    }

    private Result save(String gameId, String message) {
        try {
            ArenaStore.save(dir, gameId, data(gameId));
        } catch (IOException e) {
            return new Result(false, "Point posé en mémoire mais impossible d'écrire " + ArenaStore.file(dir, gameId) + " : " + e.getMessage());
        }
        return new Result(true, message);
    }

    public static String typeList(String gameId) {
        return String.join(", ", ArenaDefinitions.types(gameId).stream().map(PointType::id).toList());
    }

    /** Résumé « type n/max » de chaque type d'une épreuve. */
    public String summary(String gameId) {
        return String.join(" · ", summaryParts(gameId));
    }

    /** Un morceau par type de point (« Spawn joueur 4/15 »), pour les afficher un par ligne. */
    public List<String> summaryParts(String gameId) {
        List<String> parts = new ArrayList<>();
        for (PointType t : ArenaDefinitions.types(gameId)) {
            int n = count(gameId, t.id());
            parts.add(t.label() + (t.optional() ? " (facultatif)" : "") + " " + (n >= t.needed() ? "✓" : n + "/" + t.needed()));
        }
        return parts;
    }

    /** L'épreuve est complète quand chaque type est posé au maximum. */
    public boolean isComplete(String gameId) {
        boolean pointsPlaced = ArenaDefinitions.types(gameId).stream().allMatch(t -> t.optional() || count(gameId, t.id()) >= t.needed());
        return pointsPlaced && problems(gameId).isEmpty();
    }

    /** Ce qui est posé mais ne convient pas (dimensions des planchers du bon bloc par exemple). */
    public List<String> problems(String gameId) {
        if (ArenaDefinitions.TIR_REFLEXE.equals(gameId)) {
            return com.intrus.minigame.tirreflexe.TirReflexeLayout.issues(this);
        }
        if (ArenaDefinitions.TROUVE_BLOC.equals(gameId)) {
            return com.intrus.minigame.trouvebloc.TrouveBlocLayout.issues(this);
        }
        if (ArenaDefinitions.SUMO.equals(gameId)) {
            return com.intrus.minigame.sumo.SumoLayout.issues(this);
        }
        if (ArenaDefinitions.COULOIR.equals(gameId)) {
            return com.intrus.minigame.couloir.CouloirLayout.issues(this);
        }
        return ArenaDefinitions.BON_BLOC.equals(gameId)
                ? com.intrus.minigame.bonbloc.BonBlocLayout.issues(this)
                : List.of();
    }

    /** Avertissements qui n'empêchent pas de jouer (un décor facultatif ignoré par exemple). */
    public List<String> warnings(String gameId) {
        return ArenaDefinitions.COULOIR.equals(gameId) ? com.intrus.minigame.couloir.CouloirLayout.warnings(this) : List.of();
    }

    public Line line(String gameId) {
        List<PointType> types = ArenaDefinitions.types(gameId);
        String missing = types.stream()
                .filter(t -> !t.optional() && count(gameId, t.id()) < t.needed())
                .map(PointType::id)
                .findFirst()
                .orElse(types.get(0).id());
        return new Line(
                gameId,
                ArenaDefinitions.title(gameId),
                isComplete(gameId),
                summary(gameId) + java.util.stream.Stream.concat(problems(gameId).stream(), warnings(gameId).stream())
                        .map(p -> "\n⚠ " + p).collect(java.util.stream.Collectors.joining()),
                "/intrus point poser " + gameId + " " + missing);
    }

    /**
     * Ce qui empêche de lancer une partie à {@code players} joueurs côté salle du conseil : le spawn et une place
     * par joueur. Le point spectateur et les places en trop ne bloquent pas.
     */
    public List<String> councilBlockers(int players) {
        List<String> blockers = new ArrayList<>();
        String c = ArenaDefinitions.COMMUN;
        if (count(c, ArenaDefinitions.CONSEIL_SPAWN) < 1) {
            blockers.add("La salle du conseil n'est pas posée : spawn manquant (/intrus verifier).");
        }
        int places = count(c, ArenaDefinitions.CONSEIL_PLACE);
        if (places < players) {
            blockers.add("Salle du conseil : " + places + " place(s) posée(s) pour " + players + " joueurs (/intrus verifier).");
        }
        return blockers;
    }
}
