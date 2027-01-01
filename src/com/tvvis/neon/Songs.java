package com.tvvis.neon;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Finds the genre of the song Spotify is playing. Sends only the title and artist to Apple's public
 * song search, and remembers the answer. Other apps are never looked up.
 */
final class Songs implements Runnable {
    private static final String SPOTIFY = "com.spotify.tv.android";
    private final Context ctx;
    private final SharedPreferences cache;
    private HandlerThread thread;
    private Handler handler;
    private String current = "";
    private int tries;
    private long retryAt;
    /** Null while unknown. */
    volatile Style style;
    /** Goes up on every new song. */
    volatile int song;

    Songs(Context c) { ctx = c.getApplicationContext(); cache = ctx.getSharedPreferences("genres2", 0); }

    void begin() {
        end();
        thread = new HandlerThread("songs"); thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(this);
    }
    void end() { if (thread != null) { handler.removeCallbacks(this); thread.quitSafely(); thread = null; } }

    @Override public void run() {
        try { check(); } catch (Throwable t) { Log.w("Neon", "song check failed: " + t); }
        handler.postDelayed(this, 2000);
    }

    private void check() {
        MediaSessionManager m = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
        String title = null, artist = null;
        for (MediaController c : m.getActiveSessions(new ComponentName(ctx, NowPlaying.class))) {
            PlaybackState s = c.getPlaybackState(); MediaMetadata d = c.getMetadata();
            if (!SPOTIFY.equals(c.getPackageName()) || s == null || s.getState() != PlaybackState.STATE_PLAYING || d == null) continue;
            title = d.getString(MediaMetadata.METADATA_KEY_TITLE);
            artist = d.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (title == null) title = d.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
// Spotify's video tracks repeat the title as the artist, so look for a real one elsewhere.
            for (String k : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_AUTHOR, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE})
                if (artist == null || artist.isEmpty() || artist.equals(title)) { String o = d.getString(k); if (o != null && !o.isEmpty()) artist = o; }
        }
        String key = title == null || artist == null || title.isEmpty() || artist.isEmpty() ? "" : artist + " | " + title;
        if (!key.equals(current)) { current = key; style = null; tries = 0; retryAt = 0; song++; }
        if (key.isEmpty() || style != null || tries >= 3 || System.currentTimeMillis() < retryAt) return;

        String genre = cache.getString(key, null);
        String from = "saved";
        if (genre == null) {
            from = "online"; tries++; retryAt = System.currentTimeMillis() + 15000;
            try { genre = lookUp(title, artist); } catch (Exception e) { Log.w("Neon", "lookup failed: " + e); return; }
            tries = 3; // got an answer, even if it was "no match"
            if (genre != null) cache.edit().putString(key, genre).apply();
        }
        style = Style.of(genre);
        Log.i("Neon", "song=" + key + " genre=" + genre + " (" + from + ") style=" + style);
    }

    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    private static String lookUp(String title, String artist) throws Exception {
        String lead = artist.split(",|&| feat| ft\\.")[0].trim();
        String song = title.replaceAll("\\s*[\\(\\[].*?[\\)\\]]", "").split(" - ")[0].trim();
        if (artist.equals(title)) return search(song, "song", ""); // artist unknown: take the best-known song of that name
        String g = search(lead + " " + song, "song", lead);
        return g != null ? g : search(lead, "musicArtist", lead); // fall back to the artist's own genre
    }

    private static String search(String term, String entity, String lead) throws Exception {
        URL u = new URL("https://itunes.apple.com/search?country=IN&media=music&limit=5&entity=" + entity + "&term=" + URLEncoder.encode(term, "UTF-8"));
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(6000); c.setReadTimeout(6000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0 && o.size() < 500000; ) o.write(b, 0, n);
            JSONArray r = new JSONObject(o.toString("UTF-8")).getJSONArray("results");
            String want = plain(lead);
            for (int i = 0; i < r.length(); i++) {
                String who = plain(r.getJSONObject(i).optString("artistName"));
                String genre = r.getJSONObject(i).optString("primaryGenreName");
                if ((want.isEmpty() ? lead.isEmpty() : (" " + who + " ").contains(" " + want + " ")) && !genre.isEmpty()) return genre;
            }
            return null;
        } finally { c.disconnect(); }
    }
}
