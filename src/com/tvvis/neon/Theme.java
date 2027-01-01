package com.tvvis.neon;

/** Colour themes. Each squeezes a look's colours into a range of hues; ORIGINAL leaves them alone. */
enum Theme {
    ORIGINAL(0, 0, 1), OCEAN(165, 265, 1), EMBER(-20, 52, 1), CANDY(285, 365, 0.85f), FOREST(75, 175, 0.95f), GOLD(28, 52, 0.95f), ICE(185, 225, 0.45f);

    final float lo, hi, sat;
    Theme(float lo, float hi, float sat) { this.lo = lo; this.hi = hi; this.sat = sat; }

    float hue(float h) {
        h = ((h % 360) + 360) % 360;
        return this == ORIGINAL ? h : lo + (hi - lo) * (1 - Math.abs(h / 180 - 1));
    }
}
