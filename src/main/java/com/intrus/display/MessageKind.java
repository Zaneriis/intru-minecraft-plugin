package com.intrus.display;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

/**
 * Les types de message de la charte graphique : chacun a une couleur, un symbole éventuel et dit s'il porte le
 * préfixe {@code [Intrus]} dans le chat. Tout ce que le jeu affiche (chat, barre d'action, titres, boss bars)
 * choisit un type ici, jamais une couleur en dur. Exceptions assumées : les couleurs qui portent leur propre sens
 * (pack chargé ou non dans {@code /intrus liste}, types de point du setup) restent propres à leur écran.
 */
public enum MessageKind {
    /** Information neutre. */
    INFO(NamedTextColor.DARK_AQUA, "", true),
    /** Quelque chose a réussi ou est prêt. */
    SUCCESS(NamedTextColor.GREEN, "✔", true),
    /** Une action est refusée ou quelque chose a échoué. */
    ERROR(NamedTextColor.RED, "✘", true),
    /** Avertissement : départ annulé, temps écoulé, déconnexion. */
    ALERT(NamedTextColor.GOLD, "⚠", true),
    /** Tout ce qui touche au rôle de l'intrus (rouge, comme la lueur de la révélation). */
    ROLE(NamedTextColor.RED, "", true),
    /** Le vote : rose, comme la boss bar du pack. */
    VOTE(NamedTextColor.LIGHT_PURPLE, "", true),
    /** Les règles d'une épreuve. */
    RULES(NamedTextColor.YELLOW, "", true),
    /** Points qui changent de main. */
    POINTS(NamedTextColor.GOLD, "", true),
    /** Points perdus. */
    LOSS(NamedTextColor.RED, "−", true),
    /** Classements et vainqueur. */
    RESULT(NamedTextColor.GOLD, "", true),
    /** Compte à rebours de départ (titre 3-2-1, boss bar). */
    COUNTDOWN(NamedTextColor.YELLOW, "", true),
    /** Première phrase du présentateur : « Présentateur : » en bleu cyan, puis le texte blanc en italique. */
    PRESENTER_FIRST(NamedTextColor.DARK_AQUA, "", true),
    /** Phrases du présentateur après la première : sans préfixe, blanches et en italique. */
    PRESENTER_NEXT(NamedTextColor.WHITE, "", false),
    /** Lignes de classement, sans préfixe : premier en or, deuxième en gris clair, troisième en bronze. */
    RANK_1(NamedTextColor.GOLD, "", false),
    RANK_2(NamedTextColor.GRAY, "", false),
    RANK_3(TextColor.color(0xCD7F32), "", false),
    RANK_OTHER(NamedTextColor.WHITE, "", false);

    private final TextColor color;
    private final String symbol;
    private final boolean prefixed;

    MessageKind(TextColor color, String symbol, boolean prefixed) {
        this.color = color;
        this.symbol = symbol;
        this.prefixed = prefixed;
    }

    public TextColor color() {
        return color;
    }

    /** Symbole placé devant le texte dans le chat, ou chaîne vide. */
    public String symbol() {
        return symbol;
    }

    /** Vrai si le chat ajoute {@code [Intrus]} devant ; les lignes de classement n'en ont pas. */
    public boolean prefixed() {
        return prefixed;
    }

    /** Le type de la ligne de classement à la place {@code place} (1 = premier). */
    public static MessageKind rank(int place) {
        return switch (place) {
            case 1 -> RANK_1;
            case 2 -> RANK_2;
            case 3 -> RANK_3;
            default -> RANK_OTHER;
        };
    }
}
