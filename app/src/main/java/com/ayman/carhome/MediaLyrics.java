package com.ayman.carhome;

import android.media.MediaMetadata;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Prefer player-supplied timed lyrics. Look them up only when Show lyrics is tapped. */
final class MediaLyrics {
    private static final Pattern TIMESTAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET = Pattern.compile("(?im)^\\s*\\[offset:([+-]?\\d+)\\]");

    private MediaLyrics() { }

    record Track(String title, String artist, String album, long seconds) {
        String key() { return title + "|" + artist + "|" + album + "|" + seconds; }
    }

    record Cue(long millis, int start, int end) { }

    record Timed(String text, List<Cue> cues, String raw) {
        int indexAt(long position) {
            int low = 0, high = cues.size();
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (cues.get(middle).millis() <= position) low = middle + 1;
                else high = middle;
            }
            return low - 1;
        }
    }

    private record Line(long millis, String text) { }

    static Track track(MediaMetadata metadata) {
        if (metadata == null) return null;
        String title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
        String artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (title == null || title.trim().isEmpty() || artist == null || artist.trim().isEmpty()) return null;
        return new Track(title.trim(), artist.trim(), metadata.getString(MediaMetadata.METADATA_KEY_ALBUM),
                Math.round(metadata.getLong(MediaMetadata.METADATA_KEY_DURATION) / 1000.0));
    }

    static Timed embedded(MediaMetadata metadata) {
        if (metadata == null) return null;
        for (String key : metadata.keySet()) {
            String name = key.toLowerCase(Locale.ROOT);
            if (!name.endsWith("lyrics") && !name.endsWith("lrc")) continue;
            CharSequence value = metadata.getText(key);
            Timed result = value == null ? null : parse(value.toString());
            if (result != null) return result;
        }
        return null;
    }

    static Timed find(Track track) {
        Uri uri = Uri.parse("https://lrclib.net/api/search").buildUpon()
                .appendQueryParameter("track_name", track.title())
                .appendQueryParameter("artist_name", track.artist())
                .build();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(uri.toString()).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(6500);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "AymanCar for Android");
            if (connection.getResponseCode() != 200) return null;
            StringBuilder json = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                char[] chars = new char[4096];
                for (int count; (count = reader.read(chars)) != -1;) {
                    json.append(chars, 0, count);
                    if (json.length() > 2_000_000) return null;
                }
            }
            JSONArray matches = new JSONArray(json.toString());
            Timed best = null;
            double bestScore = Double.MAX_VALUE;
            for (int i = 0; i < matches.length(); i++) {
                JSONObject match = matches.getJSONObject(i);
                if (!match(track.title(), match.optString("trackName")) || !match(track.artist(), match.optString("artistName"))) continue;
                if (match.optBoolean("instrumental") || match.isNull("syncedLyrics")) continue;
                double duration = match.optDouble("duration", 0);
                double difference = track.seconds() <= 0 || duration <= 0 ? 0 : Math.abs(track.seconds() - duration);
                if (difference > 15) continue;
                double score = difference + (track.album() != null && !match(track.album(), match.optString("albumName")) ? 4 : 0);
                if (score >= bestScore) continue;
                Timed synced = parse(match.optString("syncedLyrics"));
                if (synced == null) continue;
                best = synced;
                bestScore = score;
            }
            return best;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static Timed parse(String lrc) {
        List<Line> lines = new ArrayList<>();
        Matcher offsetTag = OFFSET.matcher(lrc);
        int offset = 0;
        if (offsetTag.find()) {
            try { offset = Integer.parseInt(offsetTag.group(1)); }
            catch (NumberFormatException ignored) { }
        }
        for (String row : lrc.split("\\r?\\n")) {
            Matcher stamp = TIMESTAMP.matcher(row);
            List<Long> times = new ArrayList<>();
            int body = 0;
            while (stamp.find() && row.substring(body, stamp.start()).trim().isEmpty()) {
                long millis = (60L * Integer.parseInt(stamp.group(1)) + Integer.parseInt(stamp.group(2))) * 1000;
                String fraction = stamp.group(3);
                if (fraction != null) millis += Integer.parseInt((fraction + "00").substring(0, 3));
                times.add(Math.max(0, millis - offset));
                body = stamp.end();
            }
            String words = row.substring(body).trim();
            for (long time : times) lines.add(new Line(time, words));
        }
        lines.sort(Comparator.comparingLong(Line::millis));
        StringBuilder text = new StringBuilder();
        List<Cue> cues = new ArrayList<>();
        for (Line line : lines) {
            if (line.text().isEmpty()) {
                cues.add(new Cue(line.millis(), -1, -1));
                continue;
            }
            if (text.length() > 0) text.append('\n');
            int start = text.length();
            text.append(line.text());
            cues.add(new Cue(line.millis(), start, text.length()));
        }
        return text.length() == 0 ? null : new Timed(text.toString(), cues, lrc);
    }

    private static boolean match(String a, String b) {
        return normalize(a).equals(normalize(b));
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
    }
}
