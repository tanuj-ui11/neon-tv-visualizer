package com.tvvis.neon;

/**
 * Spots a drop: the bass goes missing for a few seconds while the music carries on, then slams back in.
 * Works on real loudness, compared with the loudest this song has been lately. No Android code, so it
 * can be tested on a computer.
 */
final class DropDetector {
    float build;    // 0..1, tension while the bass is missing
    float drop;     // 1 at the drop, fades over about a second
    float energy;   // 1 at the drop, stays up while the bass stays heavy
    int drops;

    private float ref, loudRef, fast, held, loud, missing, silent, since = 99;

    void reset() { ref = loudRef = fast = held = loud = missing = build = energy = 0; since = 99; }

    /** bass and level are real loudness, 0..1. */
    void update(float dt, float bass, float level) {
        since += dt;
        fast += (bass - fast) * Math.min(1, dt * (bass > fast ? 25 : 3.5f));
        loud += (level - loud) * Math.min(1, dt * 4);
        ref = Math.max(Math.max(fast, ref * (float) Math.exp(-dt / 70)), 0.004f);
        loudRef = Math.max(Math.max(loud, loudRef * (float) Math.exp(-dt / 70)), 0.01f);
        float b = fast / ref;
        held = Math.max(b, held * (float) Math.exp(-dt * 0.6f)); // rides over the gaps between kicks

        silent = level < 0.003f ? silent + dt : 0;
        if (silent > 0.4f) { missing = 0; build = 0; energy *= (float) Math.exp(-dt * 2); drop = 0; return; }

        boolean carriesOn = loud > loudRef * 0.12f;
        if (b < 0.38f && carriesOn) missing += dt;
        else if (b > 0.62f) {
            if (missing > 2.5f && since > 6) { drop = 1; energy = 1; drops++; since = 0; }
            missing = 0;
        }
        float want = Math.max(0, Math.min(1, (missing - 1.5f) / 6));
        build += (want - build) * Math.min(1, dt * (want > build ? 3 : 12));
        drop *= (float) Math.exp(-dt * 2.2f);
        energy *= (float) Math.exp(-dt / (held > 0.45f ? 16 : 2.2f));
    }
}
