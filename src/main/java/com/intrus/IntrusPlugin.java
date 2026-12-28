package com.intrus;

import com.intrus.arena.ArenaChecker;
import com.intrus.arena.ArenaTeleporter;
import com.intrus.arena.Arenas;
import com.intrus.command.IntrusCommand;
import com.intrus.config.ConfigService;
import com.intrus.display.BukkitDisplay;
import com.intrus.game.BukkitEnvironment;
import com.intrus.game.BukkitTicker;
import com.intrus.game.GameManager;
import com.intrus.game.PlayerListener;
import com.intrus.game.ReadyListener;
import com.intrus.roster.Roster;
import com.intrus.roster.RosterStorage;
import com.intrus.vote.HitVote;
import com.intrus.vote.VoteListener;
import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import com.intrus.arena.ArenaDefinitions;
import com.intrus.minigame.DummyMiniGame;
import com.intrus.minigame.bonbloc.BonBlocGame;
import com.intrus.minigame.bonbloc.BonBlocGuard;
import com.intrus.minigame.bonbloc.BukkitBonBlocField;
import com.intrus.minigame.coffres.BukkitCoffresField;
import com.intrus.minigame.coffres.CoffresGame;
import com.intrus.minigame.couloir.BukkitCouloirField;
import com.intrus.minigame.couloir.CouloirGame;
import com.intrus.minigame.infection.BukkitInfectionField;
import com.intrus.minigame.infection.InfectionGame;
import com.intrus.setup.BukkitSetupView;
import com.intrus.setup.SetupListener;
import com.intrus.setup.SetupManager;
import com.intrus.minigame.MiniGameRegistry;
import java.util.Random;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Point d'entrée du plugin « L'intrus ».
 *
 * <p>Le câblage des autres services (partie, vote…) arrive dans les PR suivantes. Cette classe n'est pas
 * {@code final} car MockBukkit la sous-classe dans les tests.
 */
public class IntrusPlugin extends JavaPlugin {

    private ConfigService configService;
    private GameManager gameManager;
    private SetupManager setupManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configService = new ConfigService(getConfig(), this::saveConfig);

        MiniGameRegistry registry = new MiniGameRegistry();
        DummyMiniGame.registerIn(registry); // les vraies épreuves arrivent PR par PR
        File spectatorsFile = new File(getDataFolder(), "spectateurs.yml");
        Roster roster = new Roster(RosterStorage.load(spectatorsFile), spectators -> {
            try {
                RosterStorage.save(spectatorsFile, spectators);
            } catch (IOException e) {
                getLogger().log(Level.WARNING, "Impossible de sauvegarder spectateurs.yml", e);
            }
        });
        BukkitEnvironment environment = new BukkitEnvironment(new File(getDataFolder(), "modes-spectateur.yml"));
        gameManager = new GameManager(
                configService, environment, new BukkitTicker(this), registry, new Random(), roster);
        BukkitDisplay display = new BukkitDisplay(this);
        gameManager.setDisplay(display);
        Arenas arenas = new Arenas(new File(getDataFolder(), "arenes"));
        BonBlocGuard bonBlocGuard = new BonBlocGuard();
        BukkitBonBlocField bonBlocField = new BukkitBonBlocField(this, arenas, new Random(), bonBlocGuard);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.BON_BLOC,
                "Le bon bloc",
                "Un bloc va être annoncé. Mets-toi dessus avant que tous les autres disparaissent. Le délai raccourcit à chaque round.",
                false,
                () -> new BonBlocGame(bonBlocField, display, new Random())));
        getServer().getPluginManager().registerEvents(bonBlocGuard, this);
        BukkitInfectionField infectionField = new BukkitInfectionField(this);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.INFECTION,
                "Infection",
                "Un joueur va être infecté. Chaque coup d'un infecté contamine un survivant. Le dernier survivant gagne.",
                false,
                () -> new InfectionGame(infectionField, display, new Random())));
        getServer().getPluginManager().registerEvents(infectionField, this);
        com.intrus.minigame.tirreflexe.BukkitTirReflexeField tirField =
                new com.intrus.minigame.tirreflexe.BukkitTirReflexeField(this, arenas, new Random());
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.TIR_REFLEXE,
                "Tir réflexe",
                "Zombies : tire à l'arbalète, le plus vite possible. Villageois : ne tire pas ! Rater coûte des points.",
                false,
                () -> new com.intrus.minigame.tirreflexe.TirReflexeGame(tirField, display, new Random())));
        getServer().getPluginManager().registerEvents(tirField, this);
        BukkitCoffresField coffresField = new BukkitCoffresField(arenas);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.COFFRES,
                "Les coffres de mémoire",
                "Mémorise le contenu des coffres : 1 à 4 pommes (+1 par pomme) ou de la chair putréfiée (−5). Tu as 1 minute pour en déverrouiller autant que tu veux, mais chaque ouverture t'immobilise "
                        + com.intrus.minigame.coffres.CoffresRules.seconds(com.intrus.minigame.coffres.CoffresRules.UNLOCK_TICKS) + " secondes.",
                false,
                () -> new CoffresGame(coffresField, display, new Random())));
        getServer().getPluginManager().registerEvents(coffresField, this);
        com.intrus.minigame.escalier.BukkitEscalierField escalierField = new com.intrus.minigame.escalier.BukkitEscalierField(this, arenas);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.ESCALIER,
                "L'escalier de la minorité",
                "Choisis en secret 1, 3 ou 5 (clic droit sur l'objet). Seul le groupe le moins nombreux avance, de la valeur choisie. Le premier en haut des 20 marches gagne.",
                false,
                () -> new com.intrus.minigame.escalier.EscalierGame(escalierField, display)));
        getServer().getPluginManager().registerEvents(escalierField, this);
        com.intrus.minigame.chrono.BukkitChronoField chronoField = new com.intrus.minigame.chrono.BukkitChronoField(this, arenas);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.CHRONO,
                "Chrono caché",
                "Un temps cible s'affiche. Le chrono disparaît à 5 secondes : clique sur ton objet au plus près du temps cible : ton mannequin abaisse son levier. 3 manches.",
                false,
                () -> new com.intrus.minigame.chrono.ChronoGame(chronoField, display, new Random())));
        getServer().getPluginManager().registerEvents(chronoField, this);
        BukkitCouloirField couloirField =
                new BukkitCouloirField(this, arenas, new Random());
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.COULOIR,
                "Le couloir des portes",
                "Chaque rangée a une seule bonne porte. Les autres sont piégées. Le sol s'effondre derrière vous : avancez !",
                false,
                () -> new CouloirGame(couloirField, display, new Random())));
        getServer().getPluginManager().registerEvents(couloirField, this);
        // TEMPORAIRE : /couloirtest (à supprimer avec CouloirTestCommand et l'entrée de plugin.yml)
        PluginCommand couloirTest = getCommand("couloirtest");
        if (couloirTest != null) {
            com.intrus.command.CouloirTestCommand tester = new com.intrus.command.CouloirTestCommand(this, couloirField, display);
            couloirTest.setExecutor(tester);
            couloirTest.setTabCompleter(tester);
        }
        com.intrus.minigame.trouvebloc.BukkitTrouveBlocField trouveField =
                new com.intrus.minigame.trouvebloc.BukkitTrouveBlocField(arenas);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.TROUVE_BLOC,
                "Trouve ton bloc",
                "Chacun son tour, casse un bloc de la rangée pour retrouver le tien (ta tête et ta couleur) : tu passes à la rangée suivante. Une erreur te renvoie à la première rangée. Retiens ce que tu vois : le dernier à finir perd.",
                false,
                () -> new com.intrus.minigame.trouvebloc.TrouveBlocGame(trouveField, display, new Random())));
        getServer().getPluginManager().registerEvents(trouveField, this);
        com.intrus.minigame.woolbow.BukkitWoolbowField woolbowField =
                new com.intrus.minigame.woolbow.BukkitWoolbowField(this, arenas, new Random());
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.WOOLBOW,
                "Woolbow",
                "Éclate les ballons à l'arc. Les couleurs chaudes rapportent des points, les ballons gris et noir en font perdre à tous les autres joueurs. 2 manches, points ×1 puis ×2.",
                false,
                () -> new com.intrus.minigame.woolbow.WoolbowGame(woolbowField, display, new Random())));
        getServer().getPluginManager().registerEvents(woolbowField, this);
        com.intrus.minigame.sumo.BukkitSumoField sumoField = new com.intrus.minigame.sumo.BukkitSumoField(this, arenas);
        registry.register(new MiniGameRegistry.Entry(
                ArenaDefinitions.SUMO,
                "Sumo",
                "Repousse les autres joueurs à coups de poing, sans dégâts, et reste sur la plateforme qui rétrécit. Plus tu frappes, plus tu repousses. Le dernier debout gagne.",
                false,
                () -> new com.intrus.minigame.sumo.SumoGame(sumoField, display)));
        getServer().getPluginManager().registerEvents(sumoField, this);
        configService.setKnownGames(registry::realIds);
        registry.setEnabledFilter(configService::enabledGames);
        gameManager.setSetup(new ArenaChecker(registry, arenas));
        gameManager.setTeleporter(new ArenaTeleporter(arenas));
        HitVote vote = new HitVote(display, () -> configService.settings().voteSeconds());
        gameManager.setVotePhase(vote);
        getServer().getPluginManager().registerEvents(new PlayerListener(gameManager, environment), this);
        getServer().getPluginManager().registerEvents(new ReadyListener(gameManager, display), this);
        getServer().getPluginManager().registerEvents(new VoteListener(vote), this);
        getServer().getPluginManager().registerEvents(new com.intrus.game.NoPvpListener(), this);

        BukkitSetupView setupView = new BukkitSetupView(this, new File(getDataFolder(), "inventaires-setup"));
        setupManager = new SetupManager(arenas, id -> registry.get(id).isPresent(), setupView);
        getServer().getPluginManager().registerEvents(new SetupListener(setupManager, setupView), this);

        PluginCommand command = getCommand("intrus");
        if (command != null) {
            IntrusCommand handler = new IntrusCommand(configService, gameManager, arenas, setupManager);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }
        getLogger().info("L'intrus est prêt.");
    }

    @Override
    public void onDisable() {
        if (setupManager != null) {
            setupManager.closeAll();
        }
        if (gameManager != null) {
            gameManager.stop();
        }
        try {
            // Désenregistre tous les écouteurs de paquets du plugin (HeldItemHider de Bon bloc, Infection, Sumo et Chrono).
            com.comphenix.protocol.ProtocolLibrary.getProtocolManager().removePacketListeners(this);
        } catch (RuntimeException | LinkageError e) {
            getLogger().log(Level.WARNING, "Impossible de désenregistrer les écouteurs ProtocolLib", e);
        }
        getLogger().info("L'intrus est arrêté.");
    }

    public ConfigService configService() {
        return configService;
    }

    public GameManager gameManager() {
        return gameManager;
    }
}
