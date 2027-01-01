package com.tvvis.neon;

/** Simulated songs: run with sh test.sh */
public class DropTest {
    interface Song { float[] at(float t); } // {bass, level}
    static int fails;
    static float kick(float t, float bpm) { float p = (t * bpm / 60) % 1; return (float) Math.exp(-p * 7); }

    static void run(String name, float secs, int want, Song s) {
        DropDetector d = new DropDetector(); StringBuilder at = new StringBuilder(); int n = 0; float maxBuild = 0;
        for (float t = 0; t < secs; t += 1 / 60f) {
            float[] v = s.at(t); d.update(1 / 60f, v[0], v[1]); maxBuild = Math.max(maxBuild, d.build);
            if (d.drops != n) { n = d.drops; at.append(String.format(" %.1fs", t)); }
        }
        boolean ok = n == want; if (!ok) fails++;
        System.out.printf("%s %-42s drops=%d want=%d at%s (max build %.2f)%n", ok ? "PASS" : "FAIL", name, n, want, at, maxBuild);
    }
    public static void main(String[] a) {
        run("steady club beat", 120, 0, t -> new float[]{0.2f * kick(t, 126), 0.22f});
        run("slow hip-hop beat", 120, 0, t -> new float[]{0.2f * kick(t, 75), 0.2f});
        run("breakdown then drop at 40s", 80, 1, t -> t > 30 && t < 40 ? new float[]{0.01f, 0.1f} : new float[]{0.2f * kick(t, 126), 0.22f});
        run("two drops (40s, 90s)", 120, 2, t -> (t > 30 && t < 40) || (t > 75 && t < 90) ? new float[]{0.015f, 0.12f} : new float[]{0.2f * kick(t, 126), 0.22f});
        run("quiet song, same shape", 80, 1, t -> t > 30 && t < 40 ? new float[]{0.001f, 0.012f} : new float[]{0.02f * kick(t, 126), 0.025f});
        run("one-bar fill (2s, no drop)", 80, 0, t -> t > 30 && t < 32 ? new float[]{0.01f, 0.15f} : new float[]{0.2f * kick(t, 126), 0.22f});
        run("paused 10s then resumed", 80, 0, t -> t > 30 && t < 40 ? new float[]{0, 0} : new float[]{0.2f * kick(t, 126), 0.22f});
        run("soft song, no bass", 80, 0, t -> new float[]{0.003f, 0.08f});
        run("silence", 60, 0, t -> new float[]{0, 0});
        DropDetector d = new DropDetector(); float at8 = 0, atEnd = 0;
        for (float t = 0; t < 70; t += 1 / 60f) { // drop at 40s, bass stops for good at 56s
            boolean low = (t > 30 && t < 40) || t > 56;
            d.update(1 / 60f, low ? 0.01f : 0.2f * kick(t, 126), low ? 0.1f : 0.22f);
            if (t < 48) at8 = d.energy; atEnd = d.energy;
        }
        boolean ok = at8 > 0.5f && atEnd < 0.05f; if (!ok) fails++;
        System.out.printf("%s stays wild while the beat lasts, then calms: %.2f after 8s, %.2f after the bass stops%n", ok ? "PASS" : "FAIL", at8, atEnd);
        System.exit(fails);
    }
}
