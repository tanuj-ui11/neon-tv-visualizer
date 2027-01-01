package com.tvvis.neon;

import android.service.dreams.DreamService;

/** The screensaver. Any remote button closes it. */
public class NeonDream extends DreamService {
    private NeonView view;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        view = new NeonView(this);
        setContentView(view);
    }
    @Override public void onDreamingStarted() { super.onDreamingStarted(); view.begin(); }
    @Override public void onDreamingStopped() { view.end(); super.onDreamingStopped(); }
}
