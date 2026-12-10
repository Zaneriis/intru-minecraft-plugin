package com.intrus.display;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GlyphsTest {

    /** Caractères déclarés dans dulia:hud (icon_cross = U+E001, icon_check = U+E002) : le pack doit rester aligné. */
    @Test
    void croixEtCheckUtilisentLesTexturesDuPack() {
        assertEquals("", Glyphs.MARK_NO);
        assertEquals("", Glyphs.MARK_YES);
    }
}
