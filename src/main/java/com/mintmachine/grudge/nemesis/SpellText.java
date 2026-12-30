package com.mintmachine.grudge.nemesis;

import java.util.List;

/** Spells as text: the glyphs they're made of, with spaces between them. */
final class SpellText {
    static final String AMPLIFY = "ars_nouveau:glyph_amplify";
    private static final int MOST_EFFECTS = 2;
    private static final int MOST_AMPLIFY = 2;

    private SpellText() {
    }

    /** What's left of a player's spell once everything it may not use is gone. Empty when that's nothing. */
    static String version(List<String> glyphs, List<Boolean> augments, List<? extends String> allowed) {
        StringBuilder spell = new StringBuilder();
        int effects = 0;
        int amplified = 0;
        boolean kept = false;
        for (int i = 0; i < glyphs.size(); i++) {
            String glyph = glyphs.get(i);
            if (augments.get(i)) {
                if (kept && glyph.equals(AMPLIFY) && amplified < MOST_AMPLIFY) {
                    amplified++;
                    spell.append(' ').append(glyph);
                }
            } else {
                kept = effects < MOST_EFFECTS && allowed.contains(glyph);
                if (kept) {
                    effects++;
                    amplified = 0;
                    spell.append(spell.isEmpty() ? "" : " ").append(glyph);
                }
            }
        }
        return spell.toString();
    }

    /** The effects without what makes them stronger, to tell two spells apart. */
    static String kind(String spell) {
        return spell.replace(" " + AMPLIFY, "");
    }
}
