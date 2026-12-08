package com.intrus.config;

import java.util.Locale;
import org.bukkit.configuration.ConfigurationSection;

/** Réglages de la partie lus dans config.yml (instantané non modifiable). */
public record GameSettings(
        int rounds,
        int startScore,
        int placementStep,
        int goodVote,
        int badVotePenalty,
        int abstainPenalty,
        int intrusLossCap,
        IntrusMode intrusMode,
        int intrusCount,
        double intrusRatio,
        boolean redrawEachRound,
        int councilSeconds,
        int voteSeconds,
        boolean resourcePackRequired) {

    public enum IntrusMode {
        FIXED,
        RATIO;

        public static IntrusMode parse(String raw, IntrusMode fallback) {
            if (raw == null) {
                return fallback;
            }
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return fallback;
            }
        }
    }

    public static GameSettings from(ConfigurationSection c) {
        return new GameSettings(
                Math.max(1, c.getInt("rounds", 10)),
                c.getInt("start-score", 100),
                Math.max(1, c.getInt("placement.step", 10)),
                Math.max(0, c.getInt("vote.good", 20)),
                Math.max(0, c.getInt("vote.bad-penalty", 0)),
                Math.max(0, c.getInt("vote.abstain-penalty", 20)),
                Math.max(0, c.getInt("vote.intrus-loss-cap", 200)),
                IntrusMode.parse(c.getString("intrus.mode"), IntrusMode.FIXED),
                Math.max(1, c.getInt("intrus.count", 1)),
                c.getDouble("intrus.ratio", 0.15),
                c.getBoolean("intrus.redraw-each-round", true),
                Math.max(1, c.getInt("timing.council-seconds", 30)),
                Math.max(1, c.getInt("timing.vote-seconds", 30)),
                c.getBoolean("resource-pack.required", false));
    }
}
