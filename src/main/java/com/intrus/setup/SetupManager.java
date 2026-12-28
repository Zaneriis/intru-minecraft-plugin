package com.intrus.setup;

import com.intrus.arena.Arenas;
import com.intrus.arena.ArenaDefinitions;
import com.intrus.arena.Spot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Les admins en mode setup. La vue (Bukkit) sauvegarde et rend l'inventaire, pose le kit dans la barre rapide et
 * dessine les marqueurs visibles de l'admin seul.
 */
public final class SetupManager {

    /** Ce que l'admin voit et tient en main pendant le setup. */
    public interface View {
        /** Entre en setup : sauvegarde l'inventaire, donne le kit et affiche l'arène. */
        void open(UUID admin, SetupSession session);

        /** Redessine les marqueurs et la barre d'action après un changement. */
        void refresh(UUID admin, SetupSession session);

        /** Sort du setup : retire les marqueurs et rend l'inventaire. */
        void close(UUID admin);
    }

    private final Arenas arenas;
    private final Predicate<String> knownGame;
    private final View view;
    private final Map<UUID, SetupSession> sessions = new HashMap<>();

    public SetupManager(Arenas arenas, Predicate<String> knownGame, View view) {
        this.arenas = arenas;
        this.knownGame = knownGame;
        this.view = view;
    }

    public boolean inSetup(UUID admin) {
        return sessions.containsKey(admin);
    }

    public Arenas.Result enter(UUID admin, String gameId) {
        if (!ArenaDefinitions.COMMUN.equals(gameId) && !knownGame.test(gameId)) {
            return new Arenas.Result(false, "Épreuve inconnue : " + gameId + " (ou « commun » pour la salle du conseil).");
        }
        SetupSession session = new SetupSession(gameId, arenas);
        boolean already = sessions.put(admin, session) != null;
        if (already) {
            view.refresh(admin, session);
        } else {
            view.open(admin, session);
        }
        return new Arenas.Result(true, "Mode setup : " + session.summaryLines()
                + "\nClic droit : pose un point. Clic gauche : retire le plus proche."
                + "\n/intrus setup quitter pour sortir.");
    }

    public Arenas.Result leave(UUID admin) {
        if (sessions.remove(admin) == null) {
            return new Arenas.Result(false, "Tu n'es pas en mode setup.");
        }
        view.close(admin);
        return new Arenas.Result(true, "Mode setup quitté, ton inventaire est rendu.");
    }

    public Arenas.Result place(UUID admin, Spot here) {
        SetupSession session = sessions.get(admin);
        if (session == null) {
            return new Arenas.Result(false, "Tu n'es pas en mode setup.");
        }
        Arenas.Result result = session.place(here);
        view.refresh(admin, session);
        return result;
    }

    public Arenas.Result removeNearest(UUID admin, Spot here) {
        SetupSession session = sessions.get(admin);
        if (session == null) {
            return new Arenas.Result(false, "Tu n'es pas en mode setup.");
        }
        Arenas.Result result = session.removeNearest(here);
        view.refresh(admin, session);
        return result;
    }

    /** Change de type de point ({@code delta} = 1 suivant, -1 précédent). */
    public Arenas.Result cycleType(UUID admin, int delta) {
        SetupSession session = sessions.get(admin);
        if (session == null) {
            return new Arenas.Result(false, "Tu n'es pas en mode setup.");
        }
        session.cycle(delta);
        view.refresh(admin, session);
        return new Arenas.Result(true, "Type de point : " + session.selectedType().label() + ".");
    }

    /** L'état de l'arène en cours, pour l'objet « état » du kit. */
    public Arenas.Result status(UUID admin) {
        SetupSession session = sessions.get(admin);
        if (session == null) {
            return new Arenas.Result(false, "Tu n'es pas en mode setup.");
        }
        Arenas.Line line = arenas.line(session.gameId());
        StringBuilder text = new StringBuilder(line.title());
        arenas.summaryParts(session.gameId()).forEach(part -> text.append("\n• ").append(part));
        arenas.problems(session.gameId()).forEach(problem -> text.append("\n⚠ ").append(problem));
        arenas.warnings(session.gameId()).forEach(warning -> text.append("\n⚠ ").append(warning));
        return new Arenas.Result(line.ok(), text.toString());
    }

    /** Les admins quittent en se déconnectant : leur inventaire leur est rendu. */
    public void forget(UUID admin) {
        if (sessions.remove(admin) != null) {
            view.close(admin);
        }
    }

    /** Arrêt du plugin : tous les admins retrouvent leur inventaire. */
    public void closeAll() {
        for (UUID admin : new ArrayList<>(sessions.keySet())) {
            forget(admin);
        }
    }
}
