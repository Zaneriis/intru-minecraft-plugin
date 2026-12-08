package com.intrus.game;

import java.util.List;

/** Ce que le lancement demande aux arènes posées par l'admin (salle du conseil, épreuves complètes). */
public interface SetupChecker {

    /** Blocages côté salle du conseil pour {@code players} joueurs ; vide si tout est posé. */
    List<String> councilBlockers(int players);

    /** L'épreuve peut-elle être tirée ? Une arène incomplète est retirée de la roue. */
    boolean isPlayable(String gameId);

    /** Rien à vérifier : tests et serveurs sans kit. */
    SetupChecker NONE = new SetupChecker() {
        @Override
        public List<String> councilBlockers(int players) {
            return List.of();
        }

        @Override
        public boolean isPlayable(String gameId) {
            return true;
        }
    };
}
