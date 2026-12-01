package com.ayman.carhome;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Downloads and stores timed lyrics in private app storage so later playback can use them offline. */
final class MediaLyricsCache {
    private static final int MAX_LRC_BYTES = 250_000;
    private static final long RETRY_DELAY_MS = 60_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Map<String, Long> recentMisses = new LinkedHashMap<String, Long>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > 256;
        }
    };

    private MediaLyricsCache() { }

    static void load(Context context, MediaLyrics.Track track, boolean download, Consumer<MediaLyrics.Timed> result) {
        fetch(context, track, null, download, result);
    }

    static void prefetch(Context context, MediaLyrics.Track track, MediaLyrics.Timed embedded) {
        fetch(context, track, embedded, true, null);
    }

    private static void fetch(Context context, MediaLyrics.Track track, MediaLyrics.Timed embedded,
                              boolean download, Consumer<MediaLyrics.Timed> result) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            String key = key(track);
            AtomicFile file = file(app, key);
            MediaLyrics.Timed lyrics = read(file, track);
            if (embedded != null && (lyrics == null || !lyrics.raw().equals(embedded.raw()))) {
                lyrics = embedded;
                save(file, track, embedded);
            }
            long now = SystemClock.elapsedRealtime();
            Long lastMiss = recentMisses.get(key);
            if (lyrics == null && download && online(app) && (lastMiss == null || now - lastMiss >= RETRY_DELAY_MS)) {
                lyrics = MediaLyrics.find(track);
                if (lyrics != null) save(file, track, lyrics);
                else recentMisses.put(key, now);
            }
            if (result != null) {
                MediaLyrics.Timed answer = lyrics;
                MAIN.post(() -> result.accept(answer));
            }
        });
    }

    private static boolean online(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        return network != null && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private static AtomicFile file(Context context, String key) {
        return new AtomicFile(new File(new File(context.getFilesDir(), "timed-lyrics"), key + ".lrc"));
    }

    private static String key(MediaLyrics.Track track) {
        String identity = MediaLyrics.normalize(track.title()) + "\n" + MediaLyrics.normalize(track.artist());
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            char[] hex = new char[hash.length * 2];
            String digits = "0123456789abcdef";
            for (int i = 0; i < hash.length; i++) {
                hex[i * 2] = digits.charAt((hash[i] & 0xff) >>> 4);
                hex[i * 2 + 1] = digits.charAt(hash[i] & 0xf);
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static MediaLyrics.Timed read(AtomicFile file, MediaLyrics.Track track) {
        long size = file.getBaseFile().length();
        if (size <= 0 || size > MAX_LRC_BYTES) return null;
        try {
            String data = new String(file.readFully(), StandardCharsets.UTF_8);
            int newline = data.indexOf('\n');
            if (newline <= 0) return null;
            long savedDuration = Long.parseLong(data.substring(0, newline));
            if (track.seconds() > 0 && savedDuration > 0 && Math.abs(savedDuration - track.seconds()) > 15) return null;
            return MediaLyrics.parse(data.substring(newline + 1));
        } catch (IOException | NumberFormatException ignored) {
            return null;
        }
    }

    private static void save(AtomicFile file, MediaLyrics.Track track, MediaLyrics.Timed lyrics) {
        byte[] bytes = (track.seconds() + "\n" + lyrics.raw()).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_LRC_BYTES) return;
        File directory = file.getBaseFile().getParentFile();
        if (directory == null || (!directory.isDirectory() && !directory.mkdirs())) return;
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(bytes);
            file.finishWrite(out);
        } catch (IOException ignored) {
            if (out != null) file.failWrite(out);
        }
    }
}

