package com.intrus.game;

import com.intrus.config.GameSettings;
import com.intrus.display.GameDisplay;
import com.intrus.display.MessageKind;
import com.intrus.display.Musics;
import com.intrus.display.PresenterPose;
import com.intrus.display.Sounds;
import com.intrus.display.WheelAnimation;
import com.intrus.draw.IntrusDraw;
import com.intrus.minigame.MiniGame;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.MiniGameRegistry;
import com.intrus.score.Placement;
import com.intrus.score.ScoreBook;
import com.intrus.score.VoteResolver;
import com.intrus.vote.VotePhase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Une partie, de l'arrivée dans la salle du conseil au classement final (document : « Déroulé d'une
 * partie », étapes 2 à 10). Aucune dépendance directe à Bukkit : le serveur arrive par
 * {@link GameEnvironment} et le temps par {@link Ticker}, ce qui permet de tester toute la boucle.
 *
 * <p>Boucle d'une manche : COUNCIL (tirage de l'intrus) → WHEEL (épreuve tirée) → BRIEFING (règles) → RUNNING
 * (épreuve) → VOTE (vote et révélation) → manche suivante ou fin.
 */
public final class GameSession {

    public enum Phase {
        COUNCIL,
        WHEEL,
        BRIEFING,
        RUNNING,
        VOTE,
        ENDED
    }

    /** Durée d'un fondu au noir (entrée ou sortie), d'après « Technique » : environ 10 ticks. */
    static final long FADE_TICKS = 10;

    /**
     * Après la roue, les joueurs attendent 6 s dans la salle du conseil, sans compte à rebours, puis sont téléportés
     * directement sur l'épreuve (où les règles, le « prêt » et le 3, 2, 1 se passent).
     */
    static final long BRIEFING_WAIT_TICKS = 120;

    /** Pause (3 s) après l'arrivée dans la salle du conseil, avant le présentateur ou l'annonce de l'intrus. */
    static final long COUNCIL_PAUSE_TICKS = 60;

    /** Pause (3 s) entre l'annonce de l'intrus et le départ de la roue. */
    static final long PRE_WHEEL_TICKS = 60;

    /** Durée du titre « Attribution de l'intrus : » avant que chacun apprenne son rôle. */
    static final long ATTRIBUTION_TITLE_TICKS = 40;

    /** Pause (1 s) après l'arrivée sur l'épreuve, avant les règles et le bloc « prêt ». */
    static final long ARRIVAL_PAUSE_TICKS = 20;

    /** Décompte 3, 2, 1 avant le début de l'épreuve. */
    static final long COUNTDOWN_TICKS = 60;

    /** Quand tous sont prêts, le son d'attente retentit 2,5 s avant le début du 3, 2, 1. */
    static final long PRE_COUNTDOWN_TICKS = 50;
    static final long BETWEEN_ROUNDS_TICKS = 60;

    /** Le titre de rôle (5 + 50 + 10 ticks) doit rester lisible avant que la roue ne prenne l'écran. */
    static final long ROLE_TICKS = 70;

    private final GameSettings settings;
    private final GameEnvironment env;
    private final Ticker ticker;
    /** Musique de l'épreuve en cours, s'il y en a une, et la relance prévue à la fin du morceau. */
    private Musics.Music music;
    private Ticker.Handle musicLoop;
    private final MiniGameRegistry registry;
    private final VotePhase votePhase;
    private final GameDisplay display;
    private final Teleporter teleporter;
    private final Random random;
    private final Set<UUID> players;
    private final List<String> plan;
    private final int minPlayers;
    private final Runnable onEnd;
    private final ScoreBook<UUID> scores;

    private Phase phase = Phase.COUNCIL;
    private int round;
    private Set<UUID> intrus = new LinkedHashSet<>();
    private Set<UUID> forcedIntrus = new LinkedHashSet<>();
    private Ticker.Handle pending;
    private MiniGame currentGame;
    /** L'épreuve de la manche a été préparée (arrivée faite) ; {@code prepareFailed} : sa préparation a échoué. */
    private boolean prepared;

    private boolean wheelAnnounced;

    private boolean prepareFailed;
    private List<UUID> participants = List.of();
    private int runToken;
    private int voteToken;
    /** Pendant un {@code skip}, les fondus et pauses sont sautés. */
    private boolean instant;
    /** L'intrus a déjà appris son rôle pour cette manche. */
    private boolean roleRevealed;
    /** La phase d'attribution de l'intrus (titres) a commencé : /skip ne la saute plus, il passe à la roue. */
    private boolean attributing;
    /** Étape 4 : les joueurs qui ont cliqué « Prêt », tant que {@code readyOpen} est vrai. */
    private final Set<UUID> ready = new LinkedHashSet<>();
    private boolean readyOpen;
    private boolean starting;
    /** Intrus qui brillent en rouge depuis la révélation. */
    private Set<UUID> highlighted = Set.of();
    /** La révélation finale est faite : il ne reste que l'annonce du vainqueur. */
    private boolean finishing;
    /** Joueurs de la partie actuellement déconnectés (noté ici, car le serveur les liste encore pendant l'événement). */
    private final Set<UUID> absent = new LinkedHashSet<>();
    /**
     * Joueurs partis depuis l'attribution des intrus de la manche : leur participation à l'épreuve qui suit est
     * annulée (classés derniers) même s'ils reviennent. Vidé à chaque nouvelle manche.
     */
    private final Set<UUID> droppedThisRound = new LinkedHashSet<>();
    /** Joueurs revenus après avoir quitté la manche : spectateurs jusqu'à la fin de l'épreuve. */
    private final Set<UUID> watchingRound = new LinkedHashSet<>();

    /** Partie sans écran ni téléportation (tests, épreuve lancée seule en debug). */
    public GameSession(
            GameSettings settings,
            GameEnvironment env,
            Ticker ticker,
            MiniGameRegistry registry,
            VotePhase votePhase,
            Random random,
            Collection<UUID> players,
            List<String> plan,
            int minPlayers,
            Runnable onEnd) {
        this(settings, env, ticker, registry, votePhase, GameDisplay.NONE, Teleporter.NONE, random, players, plan,
                minPlayers, onEnd);
    }

    public GameSession(
            GameSettings settings,
            GameEnvironment env,
            Ticker ticker,
            MiniGameRegistry registry,
            VotePhase votePhase,
            GameDisplay display,
            Teleporter teleporter,
            Random random,
            Collection<UUID> players,
            List<String> plan,
            int minPlayers,
            Runnable onEnd) {
        this.display = display;
        this.teleporter = teleporter;
        this.settings = settings;
        this.env = env;
        this.ticker = ticker;
        this.registry = registry;
        this.votePhase = votePhase;
        this.random = random;
        this.players = new LinkedHashSet<>(players);
        this.plan = List.copyOf(plan);
        this.minPlayers = minPlayers;
        this.onEnd = onEnd;
        this.scores = new ScoreBook<>(settings.startScore());
    }

    // ------------------------------------------------------------------ état

    public Phase phase() {
        return phase;
    }

    public int round() {
        return round;
    }

    public int totalRounds() {
        return plan.size();
    }

    public Set<UUID> intrus() {
        return Set.copyOf(intrus);
    }

    public Set<UUID> players() {
        return Set.copyOf(players);
    }

    public ScoreBook<UUID> scores() {
        return scores;
    }

    public boolean isOver() {
        return phase == Phase.ENDED;
    }

    // ----------------------------------------------------------- commandes

    public void start() {
        players.forEach(scores::register);
        env.broadcast("L'intrus : la partie commence ! " + plan.size() + " manche(s), " + players.size() + " joueurs.");
        nextRound();
    }

    /** Arrête la partie tout de suite, sans classement. */
    public void stop() {
        if (phase == Phase.ENDED) {
            return;
        }
        cancelPending();
        stopCurrentGame();
        votePhase.cancel();
        runToken++;
        voteToken++;
        display.clearCountdown();
        stopPresenter();
        display.clearReady();
        display.clearMarks();
        clearHighlight();
        display.black(audience(), false);
        display.clearScores();
        restoreWatchers();
        env.broadcast(MessageKind.ALERT, "La partie est arrêtée.");
        phase = Phase.ENDED;
        onEnd.run();
    }

    /** Passe à l'étape suivante (debug). Dans une épreuve, tous les joueurs sont ex æquo ; au vote, personne ne vote. */
    public void skip() {
        instant = true;
        try {
            skipStep();
        } finally {
            instant = false;
        }
    }

    private void skipStep() {
        clearHighlight();
        display.clearCountdown();
        if (phase == Phase.COUNCIL) {
            stopPresenter(); // le présentateur ne parle qu'en salle du conseil : ailleurs la barre d'action n'est pas à lui
        }
        display.black(audience(), false);
        if (finishing) {
            end();
            return;
        }
        switch (phase) {
            case COUNCIL -> {
                if (!attributing) {
                    // /skip coupe la présentation (ou la pause avant), jamais l'attribution de l'intrus.
                    startAttribution();
                } else {
                    startWheel();
                }
            }
            case WHEEL -> startBriefing();
            case BRIEFING -> startRunning();
            case RUNNING -> {
                stopCurrentGame();
                finishRunning(runToken, List.of(participants));
            }
            case VOTE -> {
                votePhase.cancel();
                resolveVote(voteToken, Map.of(), Set.of());
            }
            case ENDED -> {}
        }
    }

    /**
     * Impose les intrus (debug). Avant le lancement de l'épreuve ils remplacent ceux de la manche en cours ;
     * ensuite ils s'appliquent à la manche suivante.
     */
    public void setIntrus(Set<UUID> chosen) {
        Set<UUID> valid = chosen.stream().filter(players::contains).collect(Collectors.toCollection(LinkedHashSet::new));
        if (phase == Phase.COUNCIL || phase == Phase.WHEEL || phase == Phase.BRIEFING) {
            Set<UUID> before = intrus;
            intrus = valid;
            if (roleRevealed) {
                // Le rôle a déjà été annoncé : seuls les nouveaux intrus l'apprennent (sans titre, la roue est à l'écran).
                valid.stream().filter(id -> !before.contains(id)).forEach(id -> env.send(id, MessageKind.ROLE, "Tu es l'intrus !"));
            }
        } else {
            forcedIntrus = valid;
        }
    }

    // -------------------------------------------------- déconnexions

    /**
     * Un joueur de la partie se déconnecte. Une fois les intrus attribués (début de manche), partir annule sa
     * participation à l'épreuve qui suit, même s'il revient : il est classé dernier. S'il est intrus, il le reste
     * (pas de remplaçant) et le vote est sauté. Il n'empêche pas les autres de se mettre « prêt ».
     */
    public void onPlayerQuit(UUID id) {
        if (phase == Phase.ENDED || !players.contains(id) || !absent.add(id)) {
            return;
        }
        env.broadcast(MessageKind.ALERT, env.name(id) + " s'est déconnecté.");
        ready.remove(id);
        watchingRound.remove(id);
        droppedThisRound.add(id);
        if (phase == Phase.BRIEFING && readyOpen) {
            display.ready(playingOnline(), ready);
            if (playingOnline().size() < minPlayers) {
                // Plus assez de joueurs et aucun délai pour en sortir : la partie s'arrête (comme au départ de l'épreuve).
                startRunning();
            } else {
                checkAllReady();
            }
        }
    }

    /**
     * Un joueur de la partie se reconnecte : il retrouve son score et regarde en spectateur jusqu'à la fin de
     * l'épreuve de la manche (sa participation est annulée). Pendant le vote il retrouve la salle du conseil.
     */
    public void onPlayerJoin(UUID id) {
        if (phase == Phase.ENDED || !players.contains(id) || !absent.remove(id)) {
            return;
        }
        env.send(id, MessageKind.SUCCESS, "Tu es de retour dans la partie (manche " + round + "/" + plan.size() + "), tu as "
                + scores.get(id) + " points.");
        if (phase == Phase.VOTE) {
            teleporter.toCouncil(List.of(id), List.of());
            return;
        }
        if (!droppedThisRound.contains(id) && phase != Phase.RUNNING) {
            // Parti avant l'attribution des intrus de cette manche : il rejoue normalement l'épreuve qui vient.
            if (phase == Phase.BRIEFING) {
                teleporter.toArena(currentEntry().id(), List.of(id), List.of());
                if (readyOpen) {
                    display.ready(playingOnline(), ready);
                }
            } else {
                teleporter.toCouncil(List.of(id), List.of());
            }
            return;
        }
        watchingRound.add(id);
        env.setSpectatorMode(id, true);
        if (phase == Phase.BRIEFING || phase == Phase.RUNNING) {
            teleporter.toArena(currentEntry().id(), List.of(), List.of(id));
        } else {
            teleporter.toCouncil(List.of(), List.of(id));
        }
        env.send(id, MessageKind.ALERT, "Tu as quitté la manche : tu regardes jusqu'à la fin de l'épreuve.");
        if (phase == Phase.RUNNING && music != null) {
            display.music(List.of(id), music.key()); // sans attendre la prochaine relance du morceau
        }
    }

    /** Tous les joueurs qui jouent la manche sont prêts : le décompte démarre (rien tant qu'il n'y en a aucun). */
    private void checkAllReady() {
        List<UUID> online = playingOnline();
        if (!starting && !online.isEmpty() && online.stream().allMatch(ready::contains)) {
            beginCountdown();
        }
    }

    // ---------------------------------------------------------- les phases

    private void nextRound() {
        round++;
        phase = Phase.COUNCIL;
        roleRevealed = false;
        attributing = false;
        droppedThisRound.clear();
        drawIntrus();
        if (round == 1) {
            // Étape 2 : fondu au noir, salle du conseil, présentation, puis l'intrus apprend son rôle.
            transition(() -> teleporter.toCouncil(onlinePlayers(), spectatorsOnline()), () -> {
                if (instant) {
                    presenterLine(0);
                } else {
                    later(COUNCIL_PAUSE_TICKS, () -> presenterLine(0));
                }
            });
        } else {
            // Étape 9 : retour dans la salle du conseil, nouvel intrus, nouvelle roue.
            env.broadcast("Manche " + round + "/" + plan.size() + " : nouvel intrus tiré au sort.");
            later(BETWEEN_ROUNDS_TICKS + COUNCIL_PAUSE_TICKS, () -> {
                clearHighlight();
                startAttribution();
            });
        }
    }

    private void drawIntrus() {
        List<UUID> candidates = onlinePlayers();
        if (!forcedIntrus.isEmpty()) {
            intrus = forcedIntrus;
            forcedIntrus = new LinkedHashSet<>();
        } else {
            Set<UUID> kept = intrus.stream().filter(candidates::contains).collect(Collectors.toCollection(LinkedHashSet::new));
            if (round == 1 || settings.redrawEachRound() || kept.isEmpty()) {
                intrus = IntrusDraw.draw(random, candidates, IntrusDraw.count(settings, candidates.size()));
            } else {
                intrus = kept;
            }
        }
    }

    /** Seuls les intrus le savent : un message privé, sans rien montrer aux autres. */
    private void announceIntrus() {
        intrus.forEach(id -> env.send(id, MessageKind.ROLE, "Tu es l'intrus !"));
    }

    /**
     * Phase d'attribution de l'intrus : tout le monde voit « Attribution de l'intrus : », puis chacun apprend son
     * rôle (« Tu es l'intrus » ou « Tu n'es pas l'intrus »), et la roue démarre 3 s plus tard.
     */
    private void startAttribution() {
        cancelPending();
        attributing = true;
        roleRevealed = true;
        announceIntrus();
        display.title(audience(), MessageKind.ROLE, "Attribution de l'intrus :", "");
        later(ATTRIBUTION_TITLE_TICKS, this::revealRoles);
    }

    private void revealRoles() {
        List<UUID> others = audience().stream().filter(players::contains).filter(id -> !intrus.contains(id)).toList();
        display.title(intrus, MessageKind.ROLE, "Tu es l'intrus", "Sois discret");
        display.sound(intrus, Sounds.ROLE);
        display.title(others, MessageKind.ROLE, "Tu n'es pas l'intrus", "");
        later(ROLE_TICKS + PRE_WHEEL_TICKS, this::startWheel);
    }

    private void startWheel() {
        phase = Phase.WHEEL;
        MiniGameRegistry.Entry entry = currentEntry();
        wheelAnnounced = false;
        List<WheelAnimation.Frame> frames = WheelAnimation.frames(registry.wheelIds(entry.id()), entry.id(), random);
        playWheel(frames, 0);
    }

    // ---------------------------------------------- le présentateur (salle du conseil, manche 1)

    /** Le présentateur dit la phrase {@code index} : chat, son, puis ses poses « parle » ; après la dernière, la roue. */
    private void presenterLine(int index) {
        if (index >= Presenter.LINES.size()) {
            display.clearPresenter(audience());
            later(COUNCIL_PAUSE_TICKS, this::startAttribution);
            return;
        }
        // « Présentateur : » seulement sur la première phrase ; ensuite blanc et italique, sans rappel du nom.
        if (index == 0) {
            env.broadcast(MessageKind.PRESENTER_FIRST, Presenter.LINES.get(index));
        } else {
            env.broadcast(MessageKind.PRESENTER_NEXT, Presenter.LINES.get(index));
        }
        display.sound(audience(), Sounds.PRESENTER_TALK);
        presenterTalk(index, 0);
    }

    /** Pose « parle » numéro {@code step} ; une fois le son fini, le présentateur se tait. */
    private void presenterTalk(int index, long step) {
        if (step * Presenter.POSE_TICKS >= Presenter.TALK_TICKS) {
            presenterQuiet(index, Presenter.quietTicks(Presenter.LINES.get(index)));
            return;
        }
        display.presenter(audience(), PresenterPose.talking((int) step));
        later(Presenter.POSE_TICKS, () -> presenterTalk(index, step + 1));
    }

    /** Le présentateur se tait {@code remaining} ticks encore (lecture puis pause), puis la phrase suivante. */
    private void presenterQuiet(int index, long remaining) {
        if (remaining <= 0) {
            presenterLine(index + 1);
            return;
        }
        display.presenter(audience(), PresenterPose.QUIET);
        long wait = Math.min(remaining, Presenter.REFRESH_TICKS);
        later(wait, () -> presenterQuiet(index, remaining - wait));
    }

    private void stopPresenter() {
        display.clearPresenter(audience());
        display.stopSound(audience(), Sounds.PRESENTER_TALK);
    }

    /** Joue l'image {@code index} de la roue, puis programme la suivante ; après la dernière, passe aux règles. */
    private void playWheel(List<WheelAnimation.Frame> frames, int index) {
        WheelAnimation.Frame frame = frames.get(index);
        boolean last = index == frames.size() - 1;
        display.wheel(audience(), frame.left(), frame.center(), frame.right(), last,
                last ? env.gameName(currentEntry().displayName()) : null);
        display.sound(audience(), last ? Sounds.WHEEL_STOP : Sounds.WHEEL_TICK);
        if (last) {
            announceWheelResult();
            later(BRIEFING_WAIT_TICKS, this::startBriefing);
        } else {
            long wait = frames.get(index + 1).delay() - frame.delay();
            later(wait, () -> playWheel(frames, index + 1));
        }
    }

    /** Le message du tirage n'arrive qu'une fois la roue arrêtée (ou au skip), pour ne pas dévoiler l'épreuve avant. */
    private void announceWheelResult() {
        if (wheelAnnounced) {
            return;
        }
        wheelAnnounced = true;
        env.broadcast("Manche " + round + "/" + plan.size() + " : la roue s'arrête sur « "
                + env.gameName(currentEntry().displayName()) + " ».");
    }

    private void startBriefing() {
        phase = Phase.BRIEFING;
        announceWheelResult();
        // Étape 4 : fondu au noir, arrivée sur l'épreuve (l'épreuve place ses joueurs), règles.
        currentGame = currentEntry().factory().get();
        prepared = false;
        prepareFailed = false;
        transition(() -> {
            teleporter.toArena(currentEntry().id(), playingOnline(), watchersOnline());
            prepareGame();
        }, () -> {
            Runnable rules = () -> {
                env.broadcast(MessageKind.RULES, "Règles : " + currentEntry().rules());
                display.sound(audience(), Sounds.RULES);
                openReady();
            };
            if (instant) {
                rules.run();
            } else {
                later(ARRIVAL_PAUSE_TICKS, rules);
            }
        });
    }

    /** L'épreuve place ses joueurs sur son arène, sous le fondu. Une erreur n'arrête pas la partie. */
    private void prepareGame() {
        participants = playingOnline();
        try {
            currentGame.prepare(new Context(runToken));
            prepared = true;
        } catch (RuntimeException e) {
            env.broadcast(MessageKind.ERROR, "Erreur dans l'épreuve « " + env.gameName(currentEntry().displayName()) + " » : " + e);
            prepareFailed = true;
            stopCurrentGame();
        }
    }

    /** Un joueur clique son objet « prêt » (ou le reclique pour annuler). Faux si ce n'est pas le moment. */
    public boolean toggleReady(UUID id) {
        if (phase != Phase.BRIEFING || !readyOpen || !playingOnline().contains(id)) {
            return false;
        }
        boolean nowReady = ready.add(id);
        if (!nowReady) {
            ready.remove(id);
        }
        display.ready(playingOnline(), ready);
        display.sound(List.of(id), nowReady ? Sounds.READY_ON : Sounds.READY_OFF);
        if (starting && !nowReady) {
            starting = false;
            cancelPending(); // les prochaines étapes du 3, 2, 1
            display.clearCountdown();
            display.clearTitle(audience()); // le chiffre à l'écran disparaît tout de suite
            stopCountdownSounds();
            env.broadcast(MessageKind.ALERT, env.name(id) + " n'est plus prêt : le départ est annulé.");
        } else {
            checkAllReady();
        }
        return true;
    }

    private void openReady() {
        ready.clear();
        readyOpen = true;
        starting = false;
        env.broadcast("Clique sur l'objet de ta barre pour passer « Prêt ». L'épreuve démarre quand tout le monde l'est.");
        display.ready(playingOnline(), ready);
        // Pas de délai maximum : l'épreuve attend que tous les joueurs soient prêts (ou que trop peu restent).
    }

    /** Étape 4 : tout le monde est prêt, décompte 3, 2, 1 puis l'épreuve. */
    private void beginCountdown() {
        starting = true;
        display.sound(audience(), Sounds.PRE_CHRONO);
        later(PRE_COUNTDOWN_TICKS, () -> {
            display.countdown(audience(), MessageKind.COUNTDOWN, "L'épreuve démarre", COUNTDOWN_TICKS);
            countdownStep(3);
        });
    }

    /** Coupe sur-le-champ le son d'attente et les voix du 3, 2, 1 (départ annulé). */
    private void stopCountdownSounds() {
        display.stopSound(audience(), Sounds.PRE_CHRONO);
        for (int n = 1; n <= 3; n++) {
            display.stopSound(audience(), Sounds.voice(n));
        }
    }

    private void countdownStep(int n) {
        if (n == 0) {
            startRunning();
            return;
        }
        display.title(audience(), MessageKind.COUNTDOWN, String.valueOf(n), "");
        display.sound(audience(), Sounds.voice(n));
        later(COUNTDOWN_TICKS / 3, () -> countdownStep(n - 1));
    }

    private void startRunning() {
        cancelPending();
        readyOpen = false;
        starting = false;
        display.clearReady();
        display.clearCountdown();
        participants = playingOnline();
        if (participants.size() < minPlayers) {
            env.broadcast(MessageKind.ALERT, "Il ne reste pas assez de joueurs connectés : la partie s'arrête.");
            stopCurrentGame();
            end();
            return;
        }
        phase = Phase.RUNNING;
        int token = ++runToken;
        if (!prepared && !prepareFailed) {
            // Passage forcé (skip) pendant le fondu d'arrivée : l'arrivée et la préparation n'ont pas eu lieu, on les fait ici.
            currentGame = currentEntry().factory().get();
            teleporter.toArena(currentEntry().id(), playingOnline(), watchersOnline());
            prepareGame();
        }
        if (prepareFailed) {
            // L'épreuve n'a pas pu être préparée : on ne la démarre pas, la manche se termine sans elle.
            finishRunning(token, List.of(participants));
            return;
        }
        // Le départ de l'épreuve : la voix et l'effet « Go » en même temps.
        display.sound(audience(), Sounds.START_VOICE);
        display.sound(audience(), Sounds.START_GO);
        startMusic();
        try {
            currentGame.start(new Context(token));
        } catch (RuntimeException e) {
            env.broadcast(MessageKind.ERROR, "Erreur dans l'épreuve « " + env.gameName(currentEntry().displayName()) + " » : " + e);
            stopCurrentGame();
            finishRunning(token, List.of(participants));
        }
    }

    private void finishRunning(int token, List<List<UUID>> groups) {
        finishRunning(token, groups, null);
    }

    private void finishRunning(int token, List<List<UUID>> groups, UUID averaged) {
        if (token != runToken || phase != Phase.RUNNING) {
            return;
        }
        runToken++;
        stopCurrentGame();

        // Seuls les participants comptent, une seule fois ; ceux qui manquent au classement sont derniers.
        // Les joueurs partis pendant la manche, ou absents depuis son début, sont encore plus bas : dernier groupe.
        Set<UUID> placed = new LinkedHashSet<>();
        List<List<UUID>> clean = new ArrayList<>();
        for (List<UUID> group : groups) {
            List<UUID> g = group.stream()
                    .filter(participants::contains)
                    .filter(id -> !droppedThisRound.contains(id))
                    .filter(placed::add)
                    .toList();
            if (!g.isEmpty()) {
                clean.add(g);
            }
        }
        List<UUID> missing = participants.stream()
                .filter(p -> !placed.contains(p) && !droppedThisRound.contains(p))
                .toList();
        if (!missing.isEmpty()) {
            clean.add(missing);
        }
        Set<UUID> absentees = players.stream()
                .filter(p -> !placed.contains(p) && !missing.contains(p))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!absentees.isEmpty()) {
            clean.add(List.copyOf(absentees));
        }

        Map<UUID, Integer> ranks = Placement.ranks(clean);
        Map<UUID, Integer> points = pointsOf(clean, averaged);
        scores.addAll(points);

        env.broadcast(MessageKind.RESULT, "Classement de l'épreuve « " + env.gameName(currentEntry().displayName()) + " » :");
        ranks.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .forEach(e -> env.broadcast(
                        MessageKind.rank(e.getValue()),
                        e.getValue() + ". " + env.name(e.getKey()) + " : +" + points.get(e.getKey()) + " points"
                                + (absentees.contains(e.getKey()) ? " (absent)" : "")));
        // Étape 6 : fondu au noir et retour dans la salle du conseil, puis le vote.
        phase = Phase.VOTE;
        int councilToken = voteToken;
        transition(() -> {
            teleporter.toCouncil(onlinePlayers(), spectatorsOnline());
            // Ceux qui sont revenus en cours de manche retrouvent leur mode de jeu une fois dans la salle.
            restoreWatchers();
        }, () -> {
            if (phase == Phase.VOTE && councilToken == voteToken) {
                startVote();
            }
        });
    }

    /**
     * Points de chaque joueur du classement. Avec {@code averaged} (Infection : le patient zéro), les autres suivent le
     * barème d'une épreuve à N − 1 joueurs et lui reçoit la moyenne de ces points.
     */
    private Map<UUID, Integer> pointsOf(List<List<UUID>> clean, UUID averaged) {
        int step = settings.placementStep();
        Map<UUID, Integer> points = Placement.pointsFor(clean, step);
        if (averaged == null || !points.containsKey(averaged)) {
            return points;
        }
        List<List<UUID>> others = new ArrayList<>();
        for (List<UUID> group : clean) {
            List<UUID> g = group.stream().filter(id -> !id.equals(averaged)).toList();
            if (!g.isEmpty()) {
                others.add(g);
            }
        }
        Map<UUID, Integer> shifted = Placement.pointsFor(others, step);
        Map<UUID, Integer> result = new LinkedHashMap<>();
        for (UUID id : points.keySet()) {
            result.put(id, id.equals(averaged) ? (int) Math.round(step * points.size() / 2.0) : shifted.get(id));
        }
        return result;
    }

    private void startVote() {
        phase = Phase.VOTE;
        int token = ++voteToken;
        if (intrus.stream().noneMatch(id -> participants.contains(id) && !absent.contains(id))) {
            env.broadcast(MessageKind.VOTE, "L'intrus ne joue pas cette manche : pas de vote.");
            resolveVote(token, Map.of(), Set.of());
            return;
        }
        List<UUID> voters = participants.stream().filter(id -> !absent.contains(id)).toList();
        votePhase.start(voters, intrus, env, ticker, (votes, who) -> resolveVote(token, votes, who));
    }

    private void resolveVote(int token, Map<UUID, UUID> votes, Collection<UUID> voters) {
        if (token != voteToken || phase != Phase.VOTE) {
            return;
        }
        voteToken++;
        env.broadcast(MessageKind.ROLE, "L'intrus était : " + names(intrus));
        display.title(audience(), MessageKind.ROLE, "", "L'intrus était : " + names(intrus));
        display.sound(audience(), Sounds.REVEAL);
        highlighted = intrus.stream().filter(id -> !absent.contains(id)).collect(Collectors.toUnmodifiableSet());
        display.highlight(highlighted, true);
        showBeams(votes);

        VoteResolver.Rules rules = new VoteResolver.Rules(
                settings.goodVote(), settings.badVotePenalty(), settings.abstainPenalty(), settings.intrusLossCap());
        List<VoteResolver.Transfer<UUID>> transfers = VoteResolver.resolve(intrus, votes, voters, rules);
        scores.apply(transfers);
        syncScores(); // pas de fondu ici : sans ça les points sous les pseudos resteraient ceux d'avant le vote
        for (VoteResolver.Transfer<UUID> t : transfers) {
            switch (t.reason()) {
                case GOOD_VOTE -> env.broadcast(
                        MessageKind.POINTS, env.name(t.from()) + " donne " + t.amount() + " points à " + env.name(t.to()));
                case BAD_VOTE -> env.broadcast(MessageKind.LOSS, env.name(t.from()) + " perd " + t.amount() + " points (mauvais vote)");
                case ABSTENTION -> env.broadcast(MessageKind.LOSS, env.name(t.from()) + " perd " + t.amount() + " points (pas de vote)");
            }
        }
        broadcastStandings("Classement général :");

        if (round >= plan.size()) {
            if (instant) {
                end();
            } else {
                // Laisse le titre de révélation à l'écran avant l'annonce du vainqueur.
                finishing = true;
                later(BETWEEN_ROUNDS_TICKS, this::end);
            }
        } else {
            nextRound();
        }
    }

    /** Un faisceau jaune de la tête de l'intrus désigné vers la tête de chaque joueur qui l'a bien trouvé. */
    private void showBeams(Map<UUID, UUID> votes) {
        Map<UUID, List<UUID>> byIntrus = new LinkedHashMap<>();
        votes.forEach((voter, target) -> {
            if (intrus.contains(target) && !intrus.contains(voter) && !absent.contains(target)) {
                byIntrus.computeIfAbsent(target, k -> new ArrayList<>()).add(voter);
            }
        });
        byIntrus.forEach(display::beams);
    }

    private void restoreWatchers() {
        watchingRound.forEach(id -> env.setSpectatorMode(id, false));
        watchingRound.clear();
    }

    private void end() {
        cancelPending();
        restoreWatchers();
        finishing = false;
        readyOpen = false;
        clearHighlight();
        display.clearReady();
        display.clearCountdown();
        display.clearScores();
        phase = Phase.ENDED;
        broadcastStandings("Classement final :");
        List<UUID> ranked = standings();
        if (!ranked.isEmpty()) {
            int top = scores.get(ranked.get(0));
            String winners = names(ranked.stream().filter(id -> scores.get(id) == top).toList());
            env.broadcast(MessageKind.RESULT, "Vainqueur : " + winners);
            display.title(audience(), MessageKind.RESULT, "Vainqueur", winners);
            display.sound(audience(), Sounds.VICTORY);
        }
        onEnd.run();
    }

    // -------------------------------------------------------------- outils

    private MiniGameRegistry.Entry currentEntry() {
        String id = plan.get(round - 1);
        return registry.get(id).orElseThrow(() -> new IllegalStateException("épreuve inconnue : " + id));
    }

    /** Les joueurs connectés qui jouent l'épreuve de la manche (ni partis depuis l'attribution des intrus, ni revenus). */
    private List<UUID> playingOnline() {
        return onlinePlayers().stream().filter(id -> !droppedThisRound.contains(id)).toList();
    }

    private List<UUID> onlinePlayers() {
        List<UUID> online = env.onlinePlayers();
        return players.stream().filter(online::contains).filter(id -> !absent.contains(id)).toList();
    }

    private List<UUID> standings() {
        return scores.snapshot().entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue(Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private void broadcastStandings(String title) {
        env.broadcast(MessageKind.RESULT, title);
        int place = 0;
        Integer previous = null;
        int shown = 0;
        for (UUID id : standings()) {
            shown++;
            int score = scores.get(id);
            if (previous == null || score != previous) {
                place = shown;
            }
            previous = score;
            env.broadcast(MessageKind.rank(place), place + ". " + env.name(id) + " : " + score + " points");
        }
    }

    private String names(Collection<UUID> ids) {
        return ids.stream().map(env::name).collect(Collectors.joining(", "));
    }

    private void later(long ticks, Runnable task) {
        cancelPending();
        pending = ticker.schedule(ticks, task);
    }

    /**
     * Fondu au noir, {@code atBlack} pendant que l'écran est noir (téléportation), fondu de sortie, puis
     * {@code after}. Pendant un skip tout se fait d'un coup.
     */
    private void transition(Runnable atBlack, Runnable after) {
        if (instant) {
            atBlack.run();
            syncScores();
            after.run();
            return;
        }
        display.sound(audience(), Sounds.FADE_WHOOSH);
        display.black(audience(), true);
        later(FADE_TICKS, () -> {
            atBlack.run();
            syncScores();
            display.black(audience(), false);
            later(FADE_TICKS, after);
        });
    }

    /** Points sous les pseudos : à jour et visibles dans la salle du conseil (conseil et vote), cachés dans l'arène. */
    private void syncScores() {
        display.scores(scores.snapshot());
        display.showScores(phase == Phase.COUNCIL || phase == Phase.WHEEL || phase == Phase.VOTE);
    }

    /** Tous les joueurs connectés, spectateurs compris : le décor commun est pour tout le monde. */
    private Collection<UUID> audience() {
        return env.onlinePlayers().stream().filter(id -> !absent.contains(id)).toList();
    }

    /** Spectateurs de la partie et joueurs revenus qui regardent l'épreuve. */
    private List<UUID> watchersOnline() {
        List<UUID> all = new ArrayList<>(spectatorsOnline());
        watchingRound.stream().filter(id -> !absent.contains(id)).forEach(all::add);
        return all;
    }

    private List<UUID> spectatorsOnline() {
        return env.onlinePlayers().stream().filter(p -> !players.contains(p)).toList();
    }

    private void clearHighlight() {
        if (!highlighted.isEmpty()) {
            display.highlight(highlighted, false);
            highlighted = Set.of();
        }
    }

    private void cancelPending() {
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
    }

    private void startMusic() {
        stopMusic();
        music = Musics.forGame(currentEntry().id()).orElse(null);
        if (music != null) {
            playMusic(music);
        }
    }

    /** Minecraft ne boucle pas les sons : on rejoue le morceau dès qu'il se termine. */
    private void playMusic(Musics.Music m) {
        display.music(audience(), m.key());
        musicLoop = ticker.schedule(m.durationTicks(), () -> playMusic(m));
    }

    private void stopMusic() {
        if (musicLoop != null) {
            musicLoop.cancel();
            musicLoop = null;
        }
        if (music != null) {
            display.stopSound(env.onlinePlayers(), music.key());
            music = null;
        }
    }

    private void stopCurrentGame() {
        stopMusic();
        if (currentGame != null) {
            MiniGame game = currentGame;
            currentGame = null;
            game.stop();
        }
    }

    private final class Context implements MiniGameContext {

        private final int token;

        Context(int token) {
            this.token = token;
        }

        @Override
        public List<UUID> participants() {
            return participants;
        }

        @Override
        public Set<UUID> intrus() {
            return intrus.stream().filter(participants::contains).collect(Collectors.toUnmodifiableSet());
        }

        @Override
        public GameEnvironment environment() {
            return env;
        }

        @Override
        public Ticker ticker() {
            return ticker;
        }

        @Override
        public void startMusic() {
            if (token == runToken && phase == Phase.RUNNING) {
                GameSession.this.startMusic();
            }
        }

        @Override
        public void stopMusic() {
            if (token == runToken && phase == Phase.RUNNING) {
                GameSession.this.stopMusic();
            }
        }

        @Override
        public void finish(List<List<UUID>> rankingGroups) {
            finishRunning(token, rankingGroups);
        }

        @Override
        public void finish(List<List<UUID>> rankingGroups, UUID averaged) {
            finishRunning(token, rankingGroups, averaged);
        }
    }
}
