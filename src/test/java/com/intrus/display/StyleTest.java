package com.intrus.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class StyleTest {

    private static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    @Test
    void multiLineChatIndentsFollowingLines() {
        assertEquals("[Intrus] Titre\n  • un\n  • deux", plain(Style.chat(MessageKind.INFO, "Titre\n• un\n• deux")));
    }

    @Test
    void infoIsDarkAquaAndNamesAreBoldAqua() {
        Component c = Style.render(MessageKind.INFO, "Salut " + Style.name("Alice") + " !");
        assertEquals("Salut Alice !", plain(c));
        assertEquals(3, c.children().size());
        assertEquals(NamedTextColor.DARK_AQUA, c.children().get(0).color());
        assertEquals(NamedTextColor.AQUA, c.children().get(1).color());
        assertEquals(TextDecoration.State.TRUE, c.children().get(1).decoration(TextDecoration.BOLD));
        assertEquals(NamedTextColor.DARK_AQUA, c.children().get(2).color());
    }

    @Test
    void gameNamesAreYellowNotCyan() {
        Component c = Style.render(MessageKind.INFO, Style.game("Le bon bloc"));
        assertEquals(NamedTextColor.YELLOW, c.children().get(0).color());
    }

    @Test
    void chatLinesHavePrefixAndSymbol() {
        Component ok = Style.chat(MessageKind.SUCCESS, "Prêts");
        assertEquals("[Intrus] ✔ Prêts", plain(ok));
        assertEquals("[Intrus] ✘ Non", plain(Style.chat(MessageKind.ERROR, "Non")));
        assertEquals("[Intrus] ⚠ Attention", plain(Style.chat(MessageKind.ALERT, "Attention")));
        assertEquals("[Intrus] Info", plain(Style.chat(MessageKind.INFO, "Info")));
        assertEquals(NamedTextColor.GOLD, ok.children().get(0).color());
        assertEquals(TextDecoration.State.TRUE, ok.children().get(0).decoration(TextDecoration.BOLD));
    }

    @Test
    void followingPresenterLinesAreWhiteItalicWithoutPrefix() {
        Component c = Style.chat(MessageKind.PRESENTER_NEXT, "Vous allez jouer");
        assertEquals("  Vous allez jouer", plain(c));
        assertEquals(TextDecoration.State.TRUE, c.decoration(TextDecoration.ITALIC));
        assertFalse(MessageKind.PRESENTER_NEXT.prefixed());
        assertEquals(NamedTextColor.WHITE, MessageKind.PRESENTER_NEXT.color());
    }

    @Test
    void firstPresenterLineHasCyanLabelThenWhiteItalicText() {
        Component c = Style.chat(MessageKind.PRESENTER_FIRST, "Bienvenue");
        assertEquals("[Intrus] Présentateur : Bienvenue", plain(c));
        Component label = c.children().get(1);
        Component spoken = c.children().get(2);
        assertEquals(NamedTextColor.DARK_AQUA, label.color());
        assertEquals(NamedTextColor.WHITE, spoken.children().get(0).color());
        assertEquals(TextDecoration.State.TRUE, spoken.decoration(TextDecoration.ITALIC));
    }

    @Test
    void rankLinesHaveNoPrefix() {
        assertEquals("  1. Alice", plain(Style.chat(MessageKind.rank(1), "1. Alice")));
        assertEquals(MessageKind.RANK_1, MessageKind.rank(1));
        assertEquals(MessageKind.RANK_2, MessageKind.rank(2));
        assertEquals(MessageKind.RANK_3, MessageKind.rank(3));
        assertEquals(MessageKind.RANK_OTHER, MessageKind.rank(4));
        assertFalse(MessageKind.RANK_1.prefixed());
        assertTrue(MessageKind.INFO.prefixed());
    }

    @Test
    void stripRemovesMarkers() {
        assertEquals("Alice vs Le bon bloc", Style.strip(Style.name("Alice") + " vs " + Style.game("Le bon bloc")));
    }

    @Test
    void titlesUseTheKindColorAndGraySubtitles() {
        assertEquals(NamedTextColor.RED, Style.title(MessageKind.ROLE, "Tu es l'intrus").children().get(0).color());
        assertEquals(
                NamedTextColor.GRAY,
                Style.subtitle(MessageKind.ROLE, "Tu es l'intrus", "Sois discret").children().get(0).color());
        // Sans titre, le sous-titre prend la couleur du type.
        assertEquals(NamedTextColor.RED, Style.subtitle(MessageKind.ROLE, "", "Il était là").children().get(0).color());
        assertEquals(NamedTextColor.WHITE, Style.titleColor(MessageKind.INFO));
        assertEquals(NamedTextColor.YELLOW, Style.titleColor(MessageKind.COUNTDOWN));
    }

    @Test
    void bossBarColorsFollowTheKind() {
        assertEquals(BossBar.Color.PINK, Style.bossColor(MessageKind.VOTE));
        assertEquals(BossBar.Color.GREEN, Style.bossColor(MessageKind.SUCCESS));
        assertEquals(BossBar.Color.RED, Style.bossColor(MessageKind.ALERT));
        assertEquals(BossBar.Color.YELLOW, Style.bossColor(MessageKind.COUNTDOWN));
    }
}
