package com.tvvis.neon;

import android.media.audiofx.Visualizer;
import android.util.Log;

/** Live levels from the TV's mixed sound. Nothing is recorded, saved or sent. */
final class AudioLevels {
    static final int BANDS = 16;
    final float[] band = new float[BANDS];   // 0..1, smoothed
    float bass, beat;                        // beat jumps to 1 on a hit, then fades
    int beats;                               // total hits, for logging

    final DropDetector drop = new DropDetector();
    float loudness;                          // real loudness 0..1, not evened out
    boolean demo;                            // testing: pretend music with a build-up and a drop
    private float demoT;
    private int tick;
    private final Visualizer.MeasurementPeakRms rms = new Visualizer.MeasurementPeakRms();

    private final float[] peak = new float[BANDS];
    private final int[] edge = new int[BANDS + 1];
    private Visualizer vis;
    private byte[] fft;
    final byte[] wave = new byte[1024];
    private float bassAvg, sinceBeat;

    synchronized void open() {
        close();
        try {
            vis = new Visualizer(0);         // session 0 = the whole output mix
            vis.setEnabled(false);
            vis.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            vis.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            vis.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
            vis.setEnabled(true);
            fft = new byte[vis.getCaptureSize()];
            int bins = fft.length / 2;
            for (int i = 0; i <= BANDS; i++) edge[i] = Math.max(i + 1, (int) Math.pow(bins * 0.7, i / (double) BANDS));
            for (int i = 0; i < BANDS; i++) peak[i] = 0.15f;
        } catch (Throwable t) {
            Log.e("Neon", "Sound unavailable; running without it", t);
            close();
        }
    }

    synchronized void close() {
        if (vis != null) { try { vis.setEnabled(false); } catch (Throwable ignored) { } vis.release(); vis = null; }
    }

    /** Latest sound wave, centred on 128. False when there is none. */
    synchronized boolean readWave() {
        return vis != null && vis.getCaptureSize() == wave.length && vis.getWaveForm(wave) == Visualizer.SUCCESS;
    }

    synchronized void update(float dt) {
        boolean ok = vis != null && vis.getFft(fft) == Visualizer.SUCCESS;
        if (ok && tick++ % 3 == 0 && vis.getMeasurementPeakRms(rms) == Visualizer.SUCCESS)
            loudness = rms.mRms <= -9000 ? 0 : (float) Math.pow(10, rms.mRms / 2000.0);
        if (!ok) loudness = 0;
        float low = 0;
        if (demo) demoT = (demoT + dt) % 20;
        float fall = (float) Math.exp(-dt * 6f), peakFall = (float) Math.exp(-dt * 0.25f);
        for (int i = 0; i < BANDS; i++) {
            float m = 0;
            if (ok) for (int k = edge[i]; k < Math.max(edge[i] + 1, edge[i + 1]); k++)
                m = Math.max(m, (float) Math.hypot(fft[2 * k], fft[2 * k + 1]) / 128f);
            if (demo) m = pretend(i);
            if (i < 3) low = Math.max(low, m);
            // Each band is scaled to its own recent peak, so quiet treble still shows.
            peak[i] = Math.max(Math.max(m, peak[i] * peakFall), 0.03f);
            float v = m < 0.012f ? 0 : m / peak[i];
            band[i] = Math.max(v * v, band[i] * fall);
        }
        if (demo) loudness = demoT < 6 || demoT > 13 ? 0.22f : 0.12f;
        drop.update(dt, low * loudness, loudness);
        float raw = (band[0] + band[1] + band[2]) / 3f;
        sinceBeat += dt;
        if (raw > 0.35f && raw > bassAvg * 1.25f && sinceBeat > 0.24f) { beat = 1f; beats++; sinceBeat = 0; }
        else beat *= (float) Math.exp(-dt * 5f);
        bassAvg += (raw - bassAvg) * Math.min(1f, dt * 3f);
        bass = raw;
    }

    /** 0-6 s groove, 6-13 s build-up with no bass, then the drop. */
    private float pretend(int i) {
        float beatPos = (demoT * 2.1f) % 1, kick = (float) Math.exp(-beatPos * 7);
        boolean building = demoT >= 6 && demoT <= 13;
        if (i < 4) return building ? 0.03f : 0.9f * kick;
        return building ? 0.15f + 0.35f * (demoT - 6) / 7 : 0.2f + 0.3f * (float) Math.abs(Math.sin(demoT * 5 + i));
    }
}
