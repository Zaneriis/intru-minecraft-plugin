package com.intrus.display;

/** Les quatre images du présentateur : au repos, et les trois qui s'enchaînent pendant qu'il parle. */
public enum PresenterPose {
    QUIET,
    TALK_1,
    TALK_2,
    TALK_3;

    /** L'image de la phase {@code step} de la parole : 0, 1, 2, 0, 1, 2… */
    public static PresenterPose talking(int step) {
        return switch (Math.floorMod(step, 3)) {
            case 0 -> TALK_1;
            case 1 -> TALK_2;
            default -> TALK_3;
        };
    }
}
