package com.tvvis.neon;

import java.util.Locale;

enum Style {
    ELECTRONIC(new Look[]{Look.TUNNEL, Look.STARS, Look.SUNSET, Look.KALEIDO, Look.PLASMA}, Theme.ORIGINAL, Theme.OCEAN, Theme.CANDY, Theme.ORIGINAL),
    HIPHOP(new Look[]{Look.SPEAKER, Look.SKYLINE, Look.VINYL}, Theme.ORIGINAL, Theme.GOLD, Theme.ORIGINAL, Theme.EMBER),
    ROCK(new Look[]{Look.WAVES, Look.FIRE, Look.PLASMA}, Theme.ORIGINAL, Theme.ORIGINAL, Theme.EMBER, Theme.ICE),
    POP(new Look[]{Look.RIBBONS, Look.KALEIDO, Look.SUNSET, Look.SKYLINE}, Theme.ORIGINAL, Theme.CANDY, Theme.OCEAN),
    DESI(new Look[]{Look.MANDALA, Look.RIBBONS, Look.KALEIDO}, Theme.ORIGINAL, Theme.EMBER, Theme.CANDY, Theme.GOLD),
    SOUL(new Look[]{Look.VINYL, Look.RIBBONS, Look.LIGHTS}, Theme.ORIGINAL, Theme.GOLD, Theme.CANDY),
    CHILL(new Look[]{Look.LIGHTS, Look.AURORA, Look.RAIN}, Theme.ORIGINAL, Theme.ORIGINAL, Theme.OCEAN, Theme.FOREST);

    final Look[] looks;
    final Theme[] themes;
    Style(Look[] looks, Theme... themes) { this.looks = looks; this.themes = themes; }

    private static boolean has(String g, String... words) {
        for (String w : words) if (g.contains(w)) return true;
        return false;
    }

    /** Null when the genre says nothing useful; the sound decides then. */
    static Style of(String genre) {
        if (genre == null) return null;
        String g = genre.toLowerCase(Locale.ROOT);
        if (has(g, "bollywood", "indian", "punjabi", "bhangra", "tamil", "telugu", "malayalam", "kannada", "marathi", "bengali", "gujarati",
                "haryanvi", "bhojpuri", "rajasthani", "regional", "devotional", "ghazal", "sufi", "qawwali", "carnatic", "hindustani")) return DESI;
        if (has(g, "classical", "jazz", "ambient", "new age", "easy listening", "singer/songwriter", "blues",
                "lo-fi", "lofi", "instrumental", "spiritual", "soundtrack", "folk", "acoustic", "chill", "downtempo")) return CHILL;
        if (has(g, "hip-hop", "hip hop", "rap", "trap")) return HIPHOP;
        if (has(g, "electro", "dance", "house", "techno", "trance", "dubstep", "garage", "drum", "bass", "edm")) return ELECTRONIC;
        if (has(g, "rock", "metal", "punk", "alternative", "grunge", "hardcore")) return ROCK;
        if (has(g, "r&b", "soul", "funk", "disco", "reggae", "gospel")) return SOUL;
        if (has(g, "pop", "latin", "afro", "country", "worldwide")) return POP;
        return null;
    }
}
