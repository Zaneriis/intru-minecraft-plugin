package com.intrus.display;

import java.util.Collection;
import java.util.UUID;

/**
 * Tout ce que la partie montre ou fait entendre aux joueurs : titres, roue, fondu au noir, sons, compte à
 * rebours. Les destinataires sont toujours donnés : les messages communs vont à tout le monde (spectateurs
 * compris), ce qui est réservé à l'intrus ne va qu'à lui.
 */
public interface GameDisplay {

    /** Titre et sous-titre en texte simple (les épreuves peuvent y mettre ce qu'elles veulent). */
    void title(Collection<UUID> to, String title, String subtitle);

    /** Une image de la roue ; {@code last} marque l'image finale qui reste affichée un peu plus longtemps. */
    void wheel(Collection<UUID> to, String left, String center, String right, boolean last);

    /** Fondu vers le noir ({@code on}) ou retour à l'image ({@code !on}), pour masquer les téléportations. */
    void black(Collection<UUID> to, boolean on);

    /** Joue un son du pack ({@code dulia:…}) aux destinataires. */
    void sound(Collection<UUID> to, String key);

    /** Affiche un compte à rebours dans la boss bar, qui se vide pendant {@code ticks} ticks. */
    void countdown(Collection<UUID> to, String label, long ticks);

    /** Retire la boss bar du compte à rebours. */
    void clearCountdown();

    /** Affichage qui ne fait rien : tests et épreuves lancées sans écran. */
    GameDisplay NONE = new GameDisplay() {
        @Override
        public void title(Collection<UUID> to, String title, String subtitle) {}

        @Override
        public void wheel(Collection<UUID> to, String left, String center, String right, boolean last) {}

        @Override
        public void black(Collection<UUID> to, boolean on) {}

        @Override
        public void sound(Collection<UUID> to, String key) {}

        @Override
        public void countdown(Collection<UUID> to, String label, long ticks) {}

        @Override
        public void clearCountdown() {}
    };
}
