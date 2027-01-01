package com.tvvis.neon;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Draws the looks. The song's genre picks a group of looks; songs rotate through the group. */
final class NeonView extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final int RINGS = 20, SEG = 240, SPARKS = 170, B = AudioLevels.BANDS;
    private static final float NEAR = 2.9f, FAR = 0.09f;

    private final AudioLevels audio = new AudioLevels();
    private final float[][] shape = new float[RINGS][B];
    private final float[] pos = new float[RINGS], hue = new float[RINGS], rgb = new float[3];
    private final float[] sx = new float[SPARKS], sy = new float[SPARKS], vx = new float[SPARKS], vy = new float[SPARKS], life = new float[SPARKS];

    // Everything that isn't a ring goes through one triangle batch: x, y, u, v, r, g, b
    private static final int MAX = 15000;
    private final float[] tri = new float[MAX * 7];
    private final FloatBuffer triBuf = floats(MAX * 7);
    private int tn;

    private static final int LINES = 7, PTS = 128;
    private final float[][] trace = new float[LINES][PTS];
    private final float[] px = new float[PTS], py = new float[PTS], kick = new float[9], kickHue = new float[9];
    private final float[] bx = new float[34], by = new float[34], bp = new float[34];
    private float traceClock, clock, calm;

    private final Songs songs;
    private Look shown = Look.TUNNEL, want = Look.TUNNEL;
    private Theme theme = Theme.ORIGINAL, wantTheme = Theme.ORIGINAL;
    private volatile Look fixedLook;     // chosen by hand; null = automatic
    private volatile Theme fixedTheme;
    private Style style;
    private boolean newSong = true;
    private int turn = (int) (System.currentTimeMillis() / 1000 % 60);
    private float lookFor;

    private static final int STARS = 340, FLAMES = 210, DROPS = 12;
    private final float[] stx = new float[STARS], sty = new float[STARS], stz = new float[STARS];
    private final float[] fx = new float[FLAMES], fy = new float[FLAMES], fv = new float[FLAMES], fl = new float[FLAMES];
    private final float[] dx = new float[DROPS], dy = new float[DROPS], da = new float[DROPS];
    private final float[] cap = new float[32], cx = new float[PTS], cy = new float[PTS];
    private float grid, record, rainClock;
    private float fade = 0, quietFor, heard;
    private float build, wild, boom, sinceFlash;
    private int seenDrops;
    private boolean dropped;
    private int seenSong = -1, beatsAtSong;
    private Style guess;
    private final Random rnd = new Random();
    private int ringProg, triProg, ringVbo, lastBeats;
    private int aDir, aSide, aBand, uB, uR, uW, uAmp, uRot, uAspect, uCol, tPos, tUv, tCol, tAspect;
    private float aspect = 16f / 9f, baseHue = 300, spin, flash;
    private long last, logAt;
    private int frames, slow;
    private float worst;

    NeonView(Context c) {
        super(c);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        getHolder().setFixedSize(1280, 720); // the TV scales this up; soft glows hide it
        for (int i = 0; i < RINGS; i++) { pos[i] = i / (float) RINGS; hue[i] = 300; }
        for (int i = 0; i < bx.length; i++) { bx[i] = rnd.nextFloat() * 3.6f - 1.8f; by[i] = rnd.nextFloat() * 2 - 1; bp[i] = rnd.nextFloat() * 6.28f; }
        for (int i = 0; i < STARS; i++) { stx[i] = rnd.nextFloat() * 4 - 2; sty[i] = rnd.nextFloat() * 4 - 2; stz[i] = rnd.nextFloat(); }
        for (int i = 0; i < DROPS; i++) da[i] = 9;
        songs = new Songs(c);
        setRenderer(this);
    }

    void demo(boolean on) { audio.demo = on; }
    void choose(String look, String colours) {
        if (look != null) fixedLook = Look.valueOf(look);
        if (colours != null) fixedTheme = Theme.valueOf(colours);
    }
    private static String nice(Enum<?> e) { return e.name().charAt(0) + e.name().substring(1).toLowerCase(java.util.Locale.ROOT); }
    String step(int look, int colours) {
        Look l = fixedLook != null ? fixedLook : want; Theme t = fixedTheme != null ? fixedTheme : wantTheme;
        int nl = Look.values().length, nt = Theme.values().length;
        fixedLook = l = Look.values()[(l.ordinal() + look + nl) % nl];
        fixedTheme = t = Theme.values()[(t.ordinal() + colours + nt) % nt];
        return nice(l) + "  \u2022  " + nice(t);
    }
    String automatic() { fixedLook = null; fixedTheme = null; newSong = true; return "Automatic"; }

    void begin() { audio.open(); songs.begin(); onResume(); }
    void end() { onPause(); songs.end(); audio.close(); }

    private static FloatBuffer floats(int n) {
        return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static int program(String v, String f) {
        int p = GLES20.glCreateProgram();
        for (int i = 0; i < 2; i++) {
            int s = GLES20.glCreateShader(i == 0 ? GLES20.GL_VERTEX_SHADER : GLES20.GL_FRAGMENT_SHADER);
            GLES20.glShaderSource(s, i == 0 ? v : f);
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new RuntimeException(GLES20.glGetShaderInfoLog(s));
            GLES20.glAttachShader(p, s);
        }
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException(GLES20.glGetProgramInfoLog(p));
        return p;
    }

    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        ringProg = program(
            "attribute vec2 aDir; attribute float aSide; attribute vec3 aBand;" +
            "uniform float uB[" + B + "]; uniform float uR, uW, uAmp, uAspect; uniform vec2 uRot; varying float v;" +
            "void main(){ float e = mix(uB[int(aBand.x)], uB[int(aBand.y)], aBand.z);" +
            " float r = uR * (1.0 + uAmp * e) + aSide * uW * (1.0 + e);" +
            " vec2 d = vec2(aDir.x*uRot.x - aDir.y*uRot.y, aDir.x*uRot.y + aDir.y*uRot.x);" +
            " v = aSide; gl_Position = vec4(d.x * r / uAspect, d.y * r, 0.0, 1.0); }",
            "precision mediump float; varying float v; uniform vec3 uCol;" +
            "void main(){ float a = 1.0 - abs(v); float g = a * a; float k = g * g * g;" +
            " gl_FragColor = vec4(uCol * g * 0.75 + vec3(k * 0.6) * (uCol + 0.3), 1.0); }");
        aDir = GLES20.glGetAttribLocation(ringProg, "aDir");
        aSide = GLES20.glGetAttribLocation(ringProg, "aSide");
        aBand = GLES20.glGetAttribLocation(ringProg, "aBand");
        uB = GLES20.glGetUniformLocation(ringProg, "uB");
        uR = GLES20.glGetUniformLocation(ringProg, "uR");
        uW = GLES20.glGetUniformLocation(ringProg, "uW");
        uAmp = GLES20.glGetUniformLocation(ringProg, "uAmp");
        uRot = GLES20.glGetUniformLocation(ringProg, "uRot");
        uAspect = GLES20.glGetUniformLocation(ringProg, "uAspect");
        uCol = GLES20.glGetUniformLocation(ringProg, "uCol");
        triProg = program(
            "attribute vec2 aPos, aUv; attribute vec3 aCol; uniform float uAspect; varying vec2 uv; varying vec3 col;" +
            "void main(){ uv = aUv; col = aCol; gl_Position = vec4(aPos.x / uAspect, aPos.y, 0.0, 1.0); }",
            "precision mediump float; varying vec2 uv; varying vec3 col;" +
            "void main(){ float a = max(0.0, 1.0 - dot(uv, uv)); float g = a * a; gl_FragColor = vec4(col * g + col * g * g * 0.5, 1.0); }");
        tPos = GLES20.glGetAttribLocation(triProg, "aPos");
        tUv = GLES20.glGetAttribLocation(triProg, "aUv");
        tCol = GLES20.glGetAttribLocation(triProg, "aCol");
        tAspect = GLES20.glGetUniformLocation(triProg, "uAspect");

        FloatBuffer f = floats((SEG + 1) * 2 * 6);
        for (int i = 0; i <= SEG; i++) {
            double a = 2 * Math.PI * i / SEG - Math.PI / 2;
            // Bass at the bottom, treble at the top, mirrored left and right.
            float t = i <= SEG / 2 ? i / (SEG / 2f) : (SEG - i) / (SEG / 2f);
            float b = t * (B - 1); int lo = Math.min(B - 2, (int) b);
            float m = b - lo; m = m * m * (3 - 2 * m);
            for (int side = -1; side <= 1; side += 2)
                f.put((float) Math.cos(a)).put((float) Math.sin(a)).put(side).put(lo + 0.1f).put(lo + 1.1f).put(m);
        }
        f.position(0);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0); ringVbo = id[0];
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ringVbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.capacity() * 4, f, GLES20.GL_STATIC_DRAW);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_DITHER);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        last = 0;
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        aspect = w / (float) h;
        Log.i("Neon", "surface " + w + "x" + h + " gpu=" + GLES20.glGetString(GLES20.GL_RENDERER));
    }

    private void color(float h, float s, float v) {
        h = ((theme.hue(h) % 360) + 360) % 360 / 60f; s *= theme.sat;
        for (int i = 0; i < 3; i++) {
            float k = (5 - i * 2 + h) % 6;
            rgb[i] = v * (1 - s * Math.max(0, Math.min(1, Math.min(k, 4 - k))));
        }
    }

    private void ring(float r, float w, float amp, float rot, float[] bands) {
        GLES20.glUniform1fv(uB, B, bands, 0);
        GLES20.glUniform1f(uR, r);
        GLES20.glUniform1f(uW, w);
        GLES20.glUniform1f(uAmp, amp);
        GLES20.glUniform2f(uRot, (float) Math.cos(rot), (float) Math.sin(rot));
        GLES20.glUniform3f(uCol, rgb[0] * fade, rgb[1] * fade, rgb[2] * fade);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, (SEG + 1) * 2);
    }

    /**
     * The genre (or, failing that, a guess from the sound) decides the group. Each new song takes the next
     * look and colours from it, and a long song changes every 90 seconds, never during a build-up or drop.
     */
    private void pick(float dt) {
        if (songs.song != seenSong) { seenSong = songs.song; audio.drop.reset(); heard = 0; beatsAtSong = audio.beats; guess = null; newSong = true; }
        quietFor = audio.bass > 0.02f ? 0 : quietFor + dt;
        if (quietFor < 1) heard += dt;
        if (guess == null && heard > 12) {
            float rate = (audio.beats - beatsAtSong) / heard;
            guess = rate > 1.6f ? Style.ELECTRONIC : rate > 0.8f ? Style.POP : Style.CHILL;
        }
        lookFor += dt;
        Style now = songs.style != null ? songs.style : guess;
        boolean due = lookFor > 90 && build < 0.1f && wild < 0.2f;
        if ((now != null && (newSong || now != style)) || due) {
            if (now != null) style = now;
            if (style == null) style = Style.ELECTRONIC;
            turn++;
            want = style.looks[turn % style.looks.length];
            wantTheme = style.themes[turn % style.themes.length];
            newSong = false; lookFor = 0;
        }
        Look look = fixedLook != null ? fixedLook : want;
        Theme colours = fixedTheme != null ? fixedTheme : wantTheme;
        if (look == shown && colours == theme) fade = Math.min(1, fade + dt * 1.4f);
        else if ((fade -= dt * 2f) <= 0) { fade = 0; shown = look; theme = colours; Log.i("Neon", "showing " + shown + " " + theme + " for " + style); }
    }

    private void clear(float h, float s, float v) {
        color(h, s, v * fade);
        GLES20.glClearColor(rgb[0], rgb[1], rgb[2], 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    private void ringsOn() {
        GLES20.glUseProgram(ringProg);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ringVbo);
        GLES20.glEnableVertexAttribArray(aDir);
        GLES20.glEnableVertexAttribArray(aSide);
        GLES20.glEnableVertexAttribArray(aBand);
        GLES20.glVertexAttribPointer(aDir, 2, GLES20.GL_FLOAT, false, 24, 0);
        GLES20.glVertexAttribPointer(aSide, 1, GLES20.GL_FLOAT, false, 24, 8);
        GLES20.glVertexAttribPointer(aBand, 3, GLES20.GL_FLOAT, false, 24, 12);
        GLES20.glUniform1f(uAspect, aspect);
    }

    private void ringsOff() {
        GLES20.glDisableVertexAttribArray(aDir);
        GLES20.glDisableVertexAttribArray(aSide);
        GLES20.glDisableVertexAttribArray(aBand);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    private void vert(float x, float y, float u, float v) {
        if (tn >= MAX) return;
        int o = tn++ * 7;
        tri[o] = x; tri[o + 1] = y; tri[o + 2] = u; tri[o + 3] = v;
        tri[o + 4] = rgb[0] * fade; tri[o + 5] = rgb[1] * fade; tri[o + 6] = rgb[2] * fade;
    }

    /** Soft round light in the current colour. */
    private void glow(float x, float y, float r) {
        if (tn + 6 > MAX) return;
        vert(x - r, y - r, -1, -1); vert(x + r, y - r, 1, -1); vert(x + r, y + r, 1, 1);
        vert(x - r, y - r, -1, -1); vert(x + r, y + r, 1, 1); vert(x - r, y + r, -1, 1);
    }

    /** Glowing line through px/py with half-width w. */
    private void line(float w) { line(w, PTS); }
    private void line(float w, int n) {
        if (tn + n * 6 > MAX) return;
        float ox = 0, oy = 0;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float dx = px[b] - px[a], dy = py[b] - py[a], l = (float) Math.hypot(dx, dy) + 1e-5f;
            float nx = -dy / l * w, ny = dx / l * w;
            if (i > 0) {
                float x0 = px[i - 1], y0 = py[i - 1], x1 = px[i], y1 = py[i];
                vert(x0 - ox, y0 - oy, 0, -1); vert(x0 + ox, y0 + oy, 0, 1); vert(x1 + nx, y1 + ny, 0, 1);
                vert(x0 - ox, y0 - oy, 0, -1); vert(x1 + nx, y1 + ny, 0, 1); vert(x1 - nx, y1 - ny, 0, -1);
            }
            ox = nx; oy = ny;
        }
    }

    /** Straight glowing line with half-width w0 at the start and w1 at the end. */
    private void seg(float x0, float y0, float x1, float y1, float w0, float w1) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.hypot(dx, dy) + 1e-5f, nx = -dy / l, ny = dx / l;
        if (tn + 6 > MAX) return;
        vert(x0 - nx * w0, y0 - ny * w0, 0, -1); vert(x0 + nx * w0, y0 + ny * w0, 0, 1); vert(x1 + nx * w1, y1 + ny * w1, 0, 1);
        vert(x0 - nx * w0, y0 - ny * w0, 0, -1); vert(x1 + nx * w1, y1 + ny * w1, 0, 1); vert(x1 - nx * w1, y1 - ny * w1, 0, -1);
    }

    /** Sound level at u = 0 (bass) .. 1 (treble). */
    private float at(float u) {
        float b = Math.max(0, Math.min(0.999f, u)) * (B - 1); int i = (int) b; float m = b - i; m = m * m * (3 - 2 * m);
        return audio.band[i] * (1 - m) + audio.band[i + 1] * m;
    }
    private static float sin(double a) { return (float) Math.sin(a); }
    private static float cos(double a) { return (float) Math.cos(a); }

    private void drawBatch() {
        if (tn == 0) return;
        triBuf.clear(); triBuf.put(tri, 0, tn * 7);
        GLES20.glUseProgram(triProg);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glUniform1f(tAspect, aspect);
        int[] at = {tPos, tUv, tCol}, size = {2, 2, 3}, off = {0, 2, 4};
        for (int i = 0; i < 3; i++) {
            triBuf.position(off[i]);
            GLES20.glEnableVertexAttribArray(at[i]);
            GLES20.glVertexAttribPointer(at[i], size[i], GLES20.GL_FLOAT, false, 28, triBuf);
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, tn);
        for (int i = 0; i < 3; i++) GLES20.glDisableVertexAttribArray(at[i]);
        tn = 0;
    }

    private void sparks(float dt, boolean hit, float h) {
        if (hit || dropped) {
            int n = dropped ? SPARKS : 14 + (int) (14 * wild);
            for (int i = 0; i < SPARKS && n > 0; i++) if (dropped || life[i] <= 0) {
                double a = rnd.nextFloat() * 2 * Math.PI; float v = (0.5f + rnd.nextFloat() * 0.9f) * (dropped ? 1.7f : 1 + 0.5f * wild);
                vx[i] = (float) Math.cos(a) * v; vy[i] = (float) Math.sin(a) * v;
                sx[i] = vx[i] * 0.1f; sy[i] = vy[i] * 0.1f; life[i] = 1; n--;
            }
        }
        for (int i = 0; i < SPARKS; i++) if (life[i] > 0) {
            life[i] -= dt * 0.7f; sx[i] += vx[i] * dt; sy[i] += vy[i] * dt;
            if (life[i] > 0) { color(h, 0.4f, life[i]); glow(sx[i], sy[i], 0.008f + 0.016f * life[i]); }
        }
    }

    /** Thick rings thrown outward. A drop launches three, one after another. Needs ringsOn(). */
    private void shocks(float dt, float h) {
        if (dropped) for (int i = 0; i < 3; i++) { kick[i] = 1 + i * 0.16f; kickHue[i] = h + i * 50; }
        for (int i = 0; i < kick.length; i++) if (kick[i] > 0) {
            kick[i] -= dt * 0.85f;
            if (kick[i] > 1 || kick[i] <= 0) continue;
            float t = 1 - kick[i];
            color(kickHue[i], i < 3 ? 0.45f : 0.85f, kick[i]);
            ring(0.15f + 2.2f * t, (i < 3 ? 0.07f : 0.05f) + 0.12f * t, 0, 0, audio.band);
        }
    }

    private void electronic(float dt, boolean hit) {
        clear(baseHue + 200, 0.9f - 0.5f * boom, 0.025f + 0.07f * flash + 0.30f * boom * boom);
        ringsOn();
        // Build-up: tunnel narrows, colour drains, everything trembles. Drop: warp speed.
        float speed = 0.07f + 0.13f * audio.bass + 0.16f * audio.beat + 0.15f * build + 0.22f * wild + 0.9f * boom;
        float squeeze = (1 - 0.45f * build) * (1 + 0.025f * build * (float) Math.sin(clock * 90) + 0.10f * wild * audio.beat);
        spin = (spin + dt * (0.9f * build + 0.5f * wild)) % (float) (2 * Math.PI);
        for (int i = 0; i < RINGS; i++) {
            pos[i] += dt * speed;
            if (pos[i] >= 1) {
                pos[i] -= 1;
                hue[i] = baseHue + wild * 70 * (i % 3);
                System.arraycopy(audio.band, 0, shape[i], 0, B);
            }
            float t = pos[i], s = FAR * (float) Math.pow(NEAR / FAR, t) * squeeze;
            color(hue[i], 0.85f * (1 - 0.8f * build), Math.min(1, t * 6) * Math.min(1, 0.35f + 0.25f * shape[i][1] + 0.45f * flash + 0.3f * wild));
            ring(s, s * (0.045f + 0.03f * flash + 0.035f * wild), 0.38f + 0.30f * wild, spin + t * (1.6f + 2.2f * build), shape[i]);
        }
        color(baseHue + 40, 0.55f, 0.9f);
        ring(0.11f + 0.07f * audio.bass + 0.10f * wild * audio.beat, 0.02f + 0.015f * flash, 1.1f, 0, audio.band);
        shocks(dt, baseHue);
        ringsOff();
        sparks(dt, hit, baseHue + 60);
        drawBatch();
    }

    private void hipHop(float dt, boolean hit) {
        clear(275, 0.85f - 0.4f * boom, 0.05f + 0.10f * flash + 0.28f * boom * boom);
        float squeeze = 1 - 0.45f * build + 0.25f * wild * audio.beat;
        color(285 + 35 * wild, 0.8f, (0.25f + 0.35f * audio.bass + 0.25f * wild) * (1 - 0.6f * build));
        glow(0, 0, (0.75f + 0.35f * flash) * (1 + 0.4f * wild));
        color(40, 0.75f * (1 - 0.7f * build), 0.5f + 0.5f * flash);
        glow(0, 0, 0.16f + 0.16f * audio.bass + 0.12f * boom);
        if (wild > 0.05f || dropped) sparks(dt, hit, 45);
        drawBatch();
        ringsOn();
        if (hit && !dropped) for (int i = 3; i < kick.length; i++) if (kick[i] <= 0) {
            kick[i] = 1; kickHue[i] = audio.beats % 3 == 0 ? 320 : 42; break;
        }
        shocks(dt, 42);
        // Heavy speaker rings
        for (int i = 0; i < 3; i++) {
            color(42 - i * 12 + 40 * wild * i, 0.85f * (1 - 0.7f * build), 0.85f - i * 0.2f);
            ring((0.27f + i * 0.19f + (0.10f + 0.04f * i) * audio.bass) * squeeze, 0.045f + 0.03f * flash + 0.03f * wild,
                    0.10f + 0.12f * i + 0.15f * wild, (float) Math.PI * i, audio.band);
        }
        ringsOff();
    }

    private void rock(float dt) {
        clear(0, 1, 0.03f + 0.16f * flash);
        traceClock += dt;
        if (traceClock > 0.045f) {
            traceClock = 0;
            float[] old = trace[LINES - 1];
            System.arraycopy(trace, 0, trace, 1, LINES - 1);
            trace[0] = old;
            boolean ok = audio.readWave();
            float loud = Math.min(1, 0.15f + 0.9f * audio.bass + 0.35f * flash);
            for (int i = 0; i < PTS; i++) {
                float v = ok ? ((audio.wave[i * 6] & 0xFF) - 128) / 128f : 0;
                old[i] = v * loud * (float) Math.sin(Math.PI * i / (PTS - 1)); // pinned at both edges
            }
        }
        for (int l = LINES - 1; l >= 0; l--) for (int m = l == 0 ? 1 : -1; m <= 1; m += 2) {
            for (int i = 0; i < PTS; i++) {
                px[i] = (i / (PTS - 1f) * 2 - 1) * aspect * 1.02f;
                py[i] = m * l * 0.13f + trace[l][i] * (0.85f - 0.06f * l);
            }
            if (l == 0) color(10, 0.15f, 1); else color(l * 4, 0.95f, 0.75f - 0.09f * l);
            line(l == 0 ? 0.022f + 0.02f * flash : 0.016f);
        }
        drawBatch();
    }

    private void pop() {
        clear(baseHue + 180, 0.7f, 0.06f + 0.05f * flash);
        for (int j = 0; j < 6; j++) {
            float e = (audio.band[j * 2] + audio.band[j * 2 + 1]) * 0.5f, f = 1.1f + j * 0.27f;
            for (int i = 0; i < PTS; i++) {
                float x = (i / (PTS - 1f) * 2 - 1) * aspect * 1.05f;
                px[i] = x;
                py[i] = (j - 2.5f) * 0.17f + (0.20f + 0.28f * e) * (float) Math.sin(x * f + clock * (1 + j % 3) + j * 1.3f)
                        + 0.08f * (float) Math.sin(x * 3.1f - clock * 2 + j);
            }
            color(baseHue + j * 48, 0.75f, 0.45f + 0.45f * e);
            line(0.05f + 0.07f * e);
            color(baseHue + j * 48, 0.25f, 0.55f + 0.45f * e);
            line(0.008f);
        }
        for (int i = 0; i < bx.length; i++) {
            float tw = 0.5f + 0.5f * (float) Math.sin(clock * 3 + bp[i] * 4);
            color(baseHue + i * 37, 0.3f, tw * (0.25f + 0.75f * audio.band[i % B]));
            glow(bx[i], by[i], 0.018f + 0.014f * tw);
        }
        drawBatch();
    }

    private void chill(float dt) {
        float level = 0.5f * audio.bass + 0.5f * audio.band[6];
        clear(18, 0.75f, 0.10f + 0.03f * level);
        for (int i = 0; i < bx.length; i++) {
            boolean big = i < 9;
            by[i] += dt * (big ? 0.018f : 0.045f);
            if (by[i] > 1.5f) { by[i] = -1.5f; bx[i] = (rnd.nextFloat() * 2 - 1) * aspect; }
            float x = bx[i] + 0.15f * (float) Math.sin(calm * 2 + bp[i]), e = audio.band[i % B];
            float pulse = 0.6f + 0.4f * (float) Math.sin(calm * 5 + bp[i] * 3);
            if (big) { color(8 + (i * 13) % 40 + (i % 4 == 0 ? 300 : 0), 0.7f, 0.16f + 0.14f * e); glow(x, by[i], 0.42f + 0.10f * pulse + 0.08f * e); }
            else { color(32 + i % 5 * 4, 0.45f, pulse * (0.30f + 0.6f * e)); glow(x, by[i], 0.022f + 0.02f * e); }
        }
        drawBatch();
    }

    /** Flying through stars. Slows and pales in a build-up, then jumps to hyperspace on a drop. */
    private void stars(float dt, boolean hit) {
        clear(baseHue + 220, 0.9f, 0.02f + 0.05f * flash + 0.25f * boom * boom);
        float speed = (0.10f + 0.35f * audio.bass + 0.25f * audio.beat + 0.5f * wild) * (1 - 0.8f * build) + 2.2f * boom;
        float trail = 0.012f + speed * 0.07f, c = cos(spin * 0.5), n = sin(spin * 0.5);
        color(baseHue, 0.7f, 0.25f + 0.5f * audio.bass);
        glow(0, 0, 0.07f + 0.10f * audio.bass + 0.3f * boom);
        color(baseHue, 0.8f, 0.10f + 0.16f * audio.bass); glow(0, 0, 0.9f);
        for (int i = 0; i < STARS; i++) {
            stz[i] -= dt * speed;
            if (stz[i] < 0.06f) { stz[i] = 1; stx[i] = rnd.nextFloat() * 4 - 2; sty[i] = rnd.nextFloat() * 4 - 2; }
            float k = 0.42f / stz[i], k2 = 0.42f / (stz[i] + trail);
            float x = (stx[i] * c - sty[i] * n), y = (stx[i] * n + sty[i] * c);
            if (Math.abs(x * k2) > aspect || Math.abs(y * k2) > 1) continue;
            float near = 1 - stz[i], w = Math.min(0.03f, 0.0052f / stz[i]);
            color(baseHue + i % 5 * 30, (0.55f + 0.3f * wild) * (1 - build), (0.35f + 0.65f * near) * (0.75f + 0.5f * audio.band[i % B]));
            seg(x * k2, y * k2, x * k, y * k, w * 0.4f, w);
        }
        sparks(dt, hit && wild > 0.1f, baseHue + 60);
        drawBatch();
    }

    /** Eighties sunset: striped sun, mountains made of sound, grid rushing towards you. */
    private void sunset(float dt, boolean hit) {
        float hz = -0.14f;
        clear(262, 0.8f, 0.055f + 0.05f * flash + 0.25f * boom * boom);
        float r = 0.46f + 0.05f * audio.bass + 0.08f * boom;
        color(325, 0.75f, 0.28f + 0.2f * flash + 0.2f * wild);
        glow(0, hz + 0.34f, r * 1.9f);
        for (int k = 0; k < 15; k++) {
            float t = k / 14f, y = hz + 0.34f - r + 2 * r * t, d = y - hz - 0.34f;
            if (y < hz + 0.01f) continue;
            float half = (float) Math.sqrt(Math.max(0, r * r - d * d));
            color(318 + 92 * t, 0.85f * (1 - 0.6f * build), 0.95f);
            seg(-half, y, half, y, 0.014f + 0.030f * t, 0.014f + 0.030f * t);
        }
        for (int i = 0; i < PTS; i++) {
            float x = i / (PTS - 1f) * 2 - 1, u = Math.abs(x);
            px[i] = x * aspect * 1.02f;
            py[i] = hz + 0.02f + at(1 - u) * (0.10f + 0.34f * u) + 0.03f * u * sin(i * 0.9);
        }
        color(185, 0.75f, 0.9f); line(0.013f);
        color(300, 0.8f, 0.9f); seg(-aspect, hz, aspect, hz, 0.018f, 0.018f);
        grid = (grid + dt * (0.5f + 1.0f * audio.bass + 0.8f * wild + 3 * boom) * (1 - 0.7f * build)) % 1;
        float lit = 0.45f + 0.4f * flash + 0.25f * wild;
        for (int k = 0; k < 12; k++) {
            float t = (k + grid) / 12, y = hz - (1.05f + hz) * t * t * t - 0.01f;
            color(300 + 40 * wild, 0.8f, lit * Math.min(1, t * 2.5f)); seg(-aspect, y, aspect, y, 0.003f + 0.014f * t, 0.003f + 0.014f * t);
        }
        for (int i = -14; i <= 14; i++) { color(300, 0.8f, lit * 0.8f); seg(i * 0.085f, hz, i * 0.62f, -1.05f, 0.003f, 0.012f); }
        sparks(dt, hit && wild > 0.1f, 45);
        drawBatch();
    }

    /** Petals mirrored twelve times. Warm marigold colours for MANDALA, rainbow for KALEIDO. */
    private void petals(float dt, boolean hit, boolean warm) {
        clear(warm ? 340 : baseHue + 190, 0.85f, 0.05f + 0.05f * flash + 0.25f * boom * boom);
        color(warm ? 22 : baseHue, 0.8f, 0.25f + 0.35f * audio.bass);
        glow(0, 0, 0.5f + 0.2f * audio.bass);
        int n = 24; float squeeze = (1 - 0.35f * build) * (1 + 0.12f * wild * audio.beat);
        for (int l = 0; l < 4; l++) {
            float size = (0.24f + 0.23f * l) * squeeze, turnBy = (l % 2 == 0 ? 1 : -1) * spin * (l % 2 == 0 ? 1 : 2);
            for (int i = 0; i < n; i++) {
                float u = i / (n - 1f), e = at((l + u) / 4);
                cx[i] = u * (float) Math.PI / 6;
                cy[i] = size * (0.80f + 0.20f * cos(u * Math.PI * (1 + l % 2)) + (0.35f + 0.3f * wild) * e * sin(u * Math.PI)) * (1 + 0.08f * audio.beat);
            }
            float h = warm ? new float[]{48, 28, 335, 8}[l] : baseHue + l * 62;
            for (int k = 0; k < 12; k++) {
                float base = (k / 2) * (float) Math.PI / 3 + turnBy; int way = k % 2 == 0 ? 1 : -1;
                for (int i = 0; i < n; i++) { float a = base + way * cx[i]; px[i] = cos(a) * cy[i]; py[i] = sin(a) * cy[i]; }
                color(h, 0.85f * (1 - 0.6f * build), 0.55f + 0.35f * flash + 0.25f * wild);
                line(0.014f + 0.012f * audio.band[l * 3] + 0.008f * wild, n);
                if (k % 2 == 0) { color(h + 20, 0.5f, 0.35f + 0.65f * audio.band[l * 4]); glow(px[0], py[0], 0.025f + 0.045f * audio.band[l * 4]); }
            }
        }
        color(warm ? 45 : baseHue + 180, 0.4f, 0.8f); glow(0, 0, 0.07f + 0.08f * audio.bass);
        sparks(dt, hit && (warm || wild > 0.1f), warm ? 40 : baseHue + 60);
        drawBatch();
    }

    /** City of light bars with falling caps, reflected in water. */
    private void skyline(float dt, boolean hit) {
        clear(255, 0.8f, 0.05f + 0.06f * flash + 0.22f * boom * boom);
        int n = cap.length; float floor = -0.42f, step = aspect * 1.9f / n;
        for (int i = 0; i < n; i++) {
            float u = Math.abs(i - (n - 1) / 2f) / (n / 2f), e = at(u) * (0.75f + 0.35f * wild) * (1 - 0.3f * build) + 0.05f;
            cap[i] = Math.max(e, cap[i] - dt * 0.55f);
            float x = (i - (n - 1) / 2f) * step, w = step * 0.36f;
            int cells = Math.min(18, 1 + (int) (e * 17));
            for (int k = 0; k < cells; k++) {
                float y = floor + 0.03f + k * 0.068f;
                color(268 + k * 8.5f + 30 * wild, 0.85f * (1 - 0.5f * build), 0.75f + 0.25f * flash); seg(x - w, y, x + w, y, 0.026f, 0.026f);
                if (k < 7) { color(268 + k * 8.5f, 0.85f, 0.26f - 0.035f * k); seg(x - w, 2 * floor - y, x + w, 2 * floor - y, 0.026f, 0.026f); }
            }
            float y = floor + 0.06f + Math.min(1.25f, cap[i] * 1.17f);
            color(48, 0.4f, 0.95f); seg(x - w, y, x + w, y, 0.011f, 0.011f);
        }
        sparks(dt, hit && wild > 0.1f, 45);
        drawBatch();
    }

    /** A record turning at 33 rpm; each groove shakes with its own part of the sound. */
    private void vinyl(float dt) {
        clear(20, 0.7f, 0.045f + 0.02f * flash);
        record = (record + dt * 3.49f * (1 - 0.6f * build)) % (float) (2 * Math.PI);
        for (int i = 0; i < 2; i++) { // light sliding over the grooves
            float a = 0.7f + i * (float) Math.PI + 0.06f * sin(record);
            color(35, 0.35f, 0.16f + 0.10f * audio.bass); seg(cos(a) * 0.30f, sin(a) * 0.30f, cos(a) * 0.95f, sin(a) * 0.95f, 0.05f, 0.24f);
        }
        color(baseHue, 0.75f, 0.55f + 0.35f * flash); glow(0, 0, 0.30f + 0.04f * audio.bass);
        color(baseHue + 40, 0.5f, 0.9f); // label marks show it turning
        for (int i = 0; i < 3; i++) { float a = record + i * 2.094f; seg(cos(a) * 0.07f, sin(a) * 0.07f, cos(a) * 0.17f, sin(a) * 0.17f, 0.012f, 0.012f); }
        float nx = 0.60f, ny = -0.42f;
        color(40, 0.2f, 0.7f); seg(1.38f, 0.78f, 1.20f, 0.02f, 0.022f, 0.018f); seg(1.20f, 0.02f, nx, ny, 0.018f, 0.014f); glow(1.38f, 0.78f, 0.10f);
        color(35, 0.6f, 0.4f + 0.6f * audio.beat); glow(nx, ny, 0.07f + 0.10f * audio.beat);
        drawBatch();
        ringsOn();
        for (int i = 0; i < 10; i++) {
            float e = audio.band[Math.min(B - 1, i * 3 / 2)];
            color(baseHue + i * 9, 0.6f, 0.16f + 0.7f * e);
            ring(0.34f + i * 0.060f, 0.007f + 0.010f * e, 0.05f * e, record, audio.band);
        }
        color(35, 0.3f, 0.5f); ring(0.96f, 0.014f, 0, 0, audio.band);
        ringsOff();
    }

    /** Flames fed by the bass. */
    private void fire(float dt, boolean hit) {
        clear(8, 1, 0.04f + 0.10f * flash + 0.2f * boom * boom);
        float heat = 0.35f + 0.9f * audio.bass + 0.6f * wild;
        color(14, 0.9f, 0.25f + 0.4f * audio.bass); for (int i = -2; i <= 2; i++) glow(i * 0.75f, -1.05f, 0.55f + 0.2f * audio.bass);
        for (int i = 0; i < FLAMES; i++) {
            boolean ember = i % 5 == 0;
            fl[i] -= dt * (ember ? 0.40f : 0.72f);
            if (fl[i] <= 0) {
                fl[i] = 0.6f + 0.4f * rnd.nextFloat(); fx[i] = (rnd.nextFloat() * 2 - 1) * aspect; fy[i] = -1.1f;
                fv[i] = (0.45f + 0.9f * rnd.nextFloat()) * (0.75f + heat * at(Math.abs(fx[i]) / aspect)) + 0.25f;
            }
            fy[i] += dt * fv[i] * (ember ? 1.5f : 1.25f);
            fx[i] += dt * 0.18f * sin(fy[i] * 5 + i + clock * 6);
            float life = Math.max(0, fl[i]);
            if (ember) { color(38, 0.5f, life); glow(fx[i], fy[i], 0.014f); }
            else { color(4 + 46 * life * life, 0.95f, Math.min(0.6f, 0.75f * life) * (1 - 0.4f * build)); glow(fx[i], fy[i], 0.05f + 0.17f * life); }
        }
        sparks(dt, hit, 30);
        drawBatch();
    }

    /** Plasma globe: arcs reach for the glass as each part of the sound gets louder. */
    private void plasma(float dt, boolean hit) {
        clear(265, 0.9f, 0.03f + 0.05f * flash + 0.25f * boom * boom);
        color(275, 0.8f, 0.22f + 0.2f * audio.bass); glow(0, 0, 1.0f);
        int n = 30;
        for (int i = 0; i < 16; i++) {
            float e = audio.band[i], reach = (0.28f + 0.66f * Math.min(1, e * (1 + 0.5f * wild))) * (1 - 0.35f * build), a0 = i * 2.4f + spin * (i % 2 == 0 ? 1 : -1);
            for (int k = 0; k < n; k++) {
                float t = k / (n - 1f), r = 0.07f + (reach - 0.07f) * t;
                float a = a0 + t * (0.45f * sin(t * 5 - clock * 7 + i) + 0.20f * sin(t * 13 + clock * 11 + i * 2) + 0.10f * (1 + wild) * sin(t * 29 - clock * 17 + i));
                px[k] = cos(a) * r; py[k] = sin(a) * r;
            }
            float v = 0.30f + 0.7f * e;
            color(255 + 50 * e, 0.8f, v * 0.7f); line(0.016f + 0.018f * e, n);
            color(300, 0.25f, v * 0.8f); line(0.005f, n);
            if (reach > 0.8f) { color(325, 0.6f, 0.9f); glow(px[n - 1], py[n - 1], 0.09f); }
        }
        color(285, 0.3f, 1); glow(0, 0, 0.13f + 0.09f * audio.beat);
        sparks(dt, hit && wild > 0.1f, 300);
        drawBatch();
        ringsOn(); color(240, 0.5f, 0.35f + 0.3f * flash); ring(0.96f, 0.022f, 0, 0, audio.band);
        shocks(dt, 280); ringsOff();
    }

    /** Northern lights over a few stars. */
    private void aurora(float dt) {
        clear(225, 0.85f, 0.06f);
        for (int i = 0; i < bx.length; i++) { color(210, 0.2f, 0.25f + 0.35f * (0.5f + 0.5f * sin(calm * 9 + bp[i] * 5))); glow(bx[i], by[i] * 0.6f + 0.4f, 0.010f); }
        int n = 72;
        for (int j = 0; j < 3; j++) {
            float ox = 0, oy = 0, oh = 0, oc = 0, ov = 0;
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), x = (t * 2 - 1) * aspect * 1.05f;
                float y = -0.38f + j * 0.24f + 0.16f * sin(x * 1.3 + calm * 4 + j * 2) + 0.07f * sin(x * 3.7 - calm * 6 + j);
                float e = at(Math.abs(sin(x * 0.9 + calm * 2 + j))), ray = 0.55f + 0.45f * sin(x * 11 + calm * 14 + j * 3) * sin(x * 4.3 - calm * 5);
                float h = 0.35f + 0.45f * e + 0.15f * ray, v = (0.20f + 0.45f * e) * (0.5f + 0.5f * ray), c = 130 + j * 38 + 45 * e;
                if (i > 0) {
                    color(oc, 0.8f, ov); vert(ox, oy, 0, 0); vert(ox, oy + oh, 0, 1);
                    color(c, 0.8f, v); vert(x, y + h, 0, 1);
                    color(oc, 0.8f, ov); vert(ox, oy, 0, 0); color(c, 0.8f, v); vert(x, y + h, 0, 1); vert(x, y, 0, 0);
                    // soft lower edge
                    color(oc, 0.8f, ov); vert(ox, oy, 0, 0); vert(ox, oy - 0.07f, 0, -1); color(c, 0.8f, v); vert(x, y - 0.07f, 0, -1);
                    color(oc, 0.8f, ov); vert(ox, oy, 0, 0); color(c, 0.8f, v); vert(x, y - 0.07f, 0, -1); vert(x, y, 0, 0);
                }
                ox = x; oy = y; oh = h; oc = c; ov = v;
            }
        }
        drawBatch();
    }

    /** Rain at night; notes and beats land as ripples. */
    private void rain(float dt, boolean hit) {
        clear(215, 0.75f, 0.07f);
        color(45, 0.35f, 0.5f + 0.15f * audio.bass); glow(0.95f, 0.66f, 0.20f);
        color(40, 0.5f, 0.10f + 0.08f * audio.bass); glow(0.95f, 0.66f, 0.75f);
        for (int i = 0; i < 6; i++) { float w = (0.05f + 0.03f * i) * (1 + 0.5f * audio.band[i * 2]); color(42, 0.5f, 0.22f - 0.025f * i); seg(0.95f - w, -0.26f - i * 0.11f, 0.95f + w, -0.26f - i * 0.11f, 0.018f, 0.018f); }
        rainClock += dt * (0.6f + 2.2f * audio.band[7]);
        if (hit || rainClock > 1) {
            rainClock = 0; int o = 0;
            for (int i = 1; i < DROPS; i++) if (da[i] > da[o]) o = i;
            da[o] = 0; dx[o] = (rnd.nextFloat() * 2 - 1) * aspect * 0.9f; dy[o] = -0.25f - 0.68f * rnd.nextFloat();
        }
        int n = 30;
        for (int i = 0; i < DROPS; i++) {
            da[i] += dt; if (da[i] > 3) continue;
            float deep = 0.5f + Math.min(1, -dy[i]);
            for (int k = 0; k < 2; k++) {
                float age = da[i] - k * 0.35f; if (age <= 0 || age > 2.6f) continue;
                for (int j = 0; j < n; j++) { double a = j * 2 * Math.PI / (n - 1); px[j] = dx[i] + cos(a) * age * 0.20f * deep; py[j] = dy[i] + sin(a) * age * 0.065f * deep; }
                float v = 1 - age / 2.6f; color(195 + 14 * (i % 4), 0.55f, 0.8f * v * v); line(0.010f, n);
            }
        }
        for (int i = 0; i < bx.length; i++) {
            float y = 1.1f - ((bp[i] * 0.37f + calm * (9 + i % 4)) % 1) * 2.1f;
            color(205, 0.35f, 0.22f); seg(bx[i], y, bx[i] - 0.012f, y - 0.13f, 0.002f, 0.005f);
        }
        drawBatch();
    }

    @Override public void onDrawFrame(GL10 g) {
        long now = System.nanoTime();
        float real = last == 0 ? 0.016f : (now - last) / 1e9f;
        last = now;
        float dt = Math.min(real, 0.05f);
        audio.update(dt);
        boolean hit = audio.beats != lastBeats;
        lastBeats = audio.beats;
        if (hit) baseHue += 23;
        baseHue = (baseHue + dt * 6) % 360;
        spin = (spin + dt * (0.08f + 0.25f * audio.bass)) % (float) (2 * Math.PI);
        // Bright flashes are kept under three a second, however fast the beat. Movement still follows every beat.
        sinceFlash += dt;
        if (hit && sinceFlash > 0.36f) { flash = 1; sinceFlash = 0; } else flash *= (float) Math.exp(-dt * 5);
        build = audio.drop.build; wild = audio.drop.energy; boom = audio.drop.drop;
        dropped = audio.drop.drops != seenDrops;
        if (dropped) { seenDrops = audio.drop.drops; baseHue += 120; flash = 1; sinceFlash = 0; Log.i("Neon", "DROP"); }
        clock = (clock + dt * (0.25f + 0.5f * audio.bass)) % 628.318f;
        calm = (calm + dt * 0.12f) % 628.318f;
        pick(dt);

        switch (shown) {
            case STARS: stars(dt, hit); break;
            case SUNSET: sunset(dt, hit); break;
            case KALEIDO: petals(dt, hit, false); break;
            case MANDALA: petals(dt, hit, true); break;
            case SPEAKER: hipHop(dt, hit); break;
            case SKYLINE: skyline(dt, hit); break;
            case VINYL: vinyl(dt); break;
            case WAVES: rock(dt); break;
            case FIRE: fire(dt, hit); break;
            case PLASMA: plasma(dt, hit); break;
            case RIBBONS: pop(); break;
            case AURORA: aurora(dt); break;
            case RAIN: rain(dt, hit); break;
            case LIGHTS: chill(dt); break;
            default: electronic(dt, hit);
        }

        frames++; worst = Math.max(worst, real); if (real > 0.025f) slow++;
        if (logAt == 0) logAt = now;
        if (now - logAt > 2_000_000_000L) {
            Log.i("Neon", String.format("%s fps=%.1f slow=%d worst=%.0fms bass=%.2f beats=%d build=%.2f wild=%.2f drops=%d loud=%.3f glerr=%d",
                    shown, frames * 1e9 / (now - logAt), slow, worst * 1000, audio.bass, audio.beats, build, wild, audio.drop.drops, audio.loudness, GLES20.glGetError()));
            logAt = now; frames = 0; slow = 0; worst = 0;
        }
    }
}
