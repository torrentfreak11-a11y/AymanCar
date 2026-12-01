package com.ayman.carhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Popular movies per streaming service, used as moving backgrounds on the Watch cards.
 * Netflix / Apple TV / Prime don't let other apps read their own suggestions, so the list comes from
 * JustWatch's public catalogue (what's popular on each service in Saudi Arabia), falling back to
 * Apple's top-movies chart. Everything is cached (list + images) so it still shows offline.
 */
final class Suggest {

    static final class Item {
        final String title, img, sub, url;
        Item(String title, String img) { this(title, img, "", ""); }
        Item(String title, String img, String sub, String url) { this.title = title; this.img = img; this.sub = sub; this.url = url; }
    }

    /**
     * Wide "affiche" page: cat = nfx / atp / amp / theaters / soon. Rotten Tomatoes' public browse lists
     * (popular on each service, in theaters, coming soon); JustWatch as a backup for the services.
     */
    static List<Item> loadPosters(Context ctx, String cat) { return loadPosters(ctx, cat, true); }

    /** allowNet=false: instant, from the saved pool only (shuffled). */
    static List<Item> loadPosters(Context ctx, String cat, boolean allowNet) {
        SharedPreferences p = Prefs.get(ctx);
        String key = "aff2_" + cat;
        String cached = p.getString(key, null);
        long at = p.getLong(key + "_at", 0);
        if (!allowNet) return cached != null ? shuffled(parse(cached)) : new ArrayList<>();
        // refresh at most every 30 min (each open / swipe asks again); otherwise reuse, but always in a new random order
        if (cached != null && System.currentTimeMillis() - at < MAX_AGE) return shuffled(parse(cached));
        String base;
        switch (cat) {
            case "nfx": base = "movies_at_home/affiliates:netflix~"; break;
            case "atp": base = "movies_at_home/affiliates:apple-tv-plus~"; break;
            case "amp": base = "movies_at_home/affiliates:prime-video~"; break;
            case "theaters": base = "movies_in_theaters/"; break;
            default: base = "movies_coming_soon/";
        }
        // several orderings (+ a second page) so the pool is as big as possible: ~60–120 titles per category
        JSONArray all = new JSONArray();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        sorts:
        for (String sort : new String[]{"sort:popular", "sort:newest", "sort:audience_highest", "sort:critic_highest"}) {
            String next = null;
            for (int page = 0; page < 2; page++) {
                try {
                    String[] res = rottenTomatoesPage(base + sort, next);
                    if (res == null) break;
                    merge(all, res[0], seen);
                    next = res[1];
                    if (next == null) break;
                } catch (Exception e) { break sorts; }   // offline: stop trying the rest
            }
        }
        if (cat.length() == 3) try { String jw = justWatch(cat); if (jw != null) merge(all, jw, seen); } catch (Exception ignored) { }
        if (all.length() > 0) {
            p.edit().putString(key, all.toString()).putLong(key + "_at", System.currentTimeMillis()).apply();
            return shuffled(parse(all.toString()));
        }
        return cached != null ? shuffled(parse(cached)) : new ArrayList<>();
    }

    private static void merge(JSONArray into, String json, java.util.Set<String> seen) {
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (seen.add(o.optString("t").toLowerCase(java.util.Locale.US).trim())) into.put(o);
            }
        } catch (Exception ignored) { }
    }

    private static List<Item> shuffled(List<Item> l) {
        java.util.Collections.shuffle(l);
        return l;
    }

    /** The three-app page uses the same big pools. */
    static List<Item> load(Context ctx, String provider) { return load(ctx, provider, true); }

    static List<Item> load(Context ctx, String provider, boolean allowNet) {
        List<Item> l = loadPosters(ctx, provider, allowNet);
        if (l.isEmpty() && allowNet) {
            try { String it = itunes(); if (it != null) l = shuffled(parse(it)); } catch (Exception ignored) { }
        }
        return l;
    }

    /** Returns {items json, next-page cursor or null}. */
    private static String[] rottenTomatoesPage(String path, String after) throws Exception {
        String u = "https://www.rottentomatoes.com/cnapi/browse/" + path + (after != null ? "?after=" + java.net.URLEncoder.encode(after, "UTF-8") : "");
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
        c.setRequestProperty("Accept", "application/json");
        if (c.getResponseCode() != 200) return null;
        JSONObject root = new JSONObject(read(c.getInputStream()));
        String items = rtItems(root.getJSONObject("grid").getJSONArray("list"));
        String next = null;
        JSONObject pi = root.optJSONObject("pageInfo");
        if (pi != null && pi.optBoolean("hasNextPage", false)) next = pi.optString("endCursor", null);
        return items == null ? null : new String[]{items, next};
    }

    private static String rtItems(JSONArray list) throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            String img = o.optString("posterUri", "");
            if (img.isEmpty()) continue;
            int v2 = img.indexOf("/v2/");               // resizing.flixster.com/…/164x246/v2/<original> → take the full-size original
            if (v2 > 0 && img.startsWith("http", v2 + 4)) img = img.substring(v2 + 4);
            String sub = o.optString("releaseDateText", "");
            JSONObject cs = o.optJSONObject("criticsScore");
            String sc = cs != null ? cs.optString("scorePercent", "") : "";
            if (!sc.isEmpty()) sub = (sub.isEmpty() ? "" : sub + "   ·   ") + "🍅 " + sc;
            out.put(new JSONObject().put("t", o.optString("title")).put("i", img).put("s", sub)
                    .put("u", "https://www.rottentomatoes.com" + o.optString("mediaUrl", "")));
        }
        return out.length() > 0 ? out.toString() : null;
    }

    private static final long MAX_AGE = 30L * 60 * 1000;

    private static List<Item> parse(String json) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Item(o.getString("t"), o.getString("i"), o.optString("s", ""), o.optString("u", "")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static String justWatch(String provider) throws Exception {
        String q = "query P($country: Country!, $language: Language!, $first: Int!, $filter: TitleFilter) {"
                + " popularTitles(country: $country, first: $first, filter: $filter) { edges { node {"
                + " content(country: $country, language: $language) { title posterUrl backdrops { backdropUrl } } } } } }";
        JSONObject filter = new JSONObject()
                .put("packages", new JSONArray().put(provider))
                .put("objectTypes", new JSONArray().put("MOVIE"));
        JSONObject vars = new JSONObject().put("country", "SA").put("language", "en").put("first", 40).put("filter", filter);
        JSONObject body = new JSONObject().put("query", q).put("variables", vars);

        HttpURLConnection c = (HttpURLConnection) new URL("https://apis.justwatch.com/graphql").openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AymanCar");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        if (c.getResponseCode() != 200) return null;
        JSONObject r = new JSONObject(read(c.getInputStream()));
        JSONArray edges = r.getJSONObject("data").getJSONObject("popularTitles").getJSONArray("edges");
        JSONArray out = new JSONArray();
        for (int i = 0; i < edges.length(); i++) {
            JSONObject ct = edges.getJSONObject(i).getJSONObject("node").getJSONObject("content");
            String img = null;
            JSONArray bd = ct.optJSONArray("backdrops");
            if (bd != null && bd.length() > 0) img = jwImage(bd.getJSONObject(0).optString("backdropUrl", null), "s1440");
            if (img == null) img = jwImage(ct.optString("posterUrl", null), "s592");
            if (img != null) out.put(new JSONObject().put("t", ct.getString("title")).put("i", img));
        }
        return out.length() > 0 ? out.toString() : null;
    }

    private static String jwImage(String path, String profile) {
        if (path == null || path.isEmpty() || path.equals("null")) return null;
        String s = path.replace("{profile}", profile).replace("{format}", "jpg");
        if (!s.matches(".*\\.(jpg|jpeg|webp|png)$")) s += ".jpg";
        return "https://images.justwatch.com" + s;
    }

    private static String itunes() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://itunes.apple.com/sa/rss/topmovies/limit=12/json").openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        if (c.getResponseCode() != 200) return null;
        JSONArray e = new JSONObject(read(c.getInputStream())).getJSONObject("feed").getJSONArray("entry");
        JSONArray out = new JSONArray();
        for (int i = 0; i < e.length(); i++) {
            JSONObject o = e.getJSONObject(i);
            JSONArray imgs = o.getJSONArray("im:image");
            String img = imgs.getJSONObject(imgs.length() - 1).getString("label").replaceAll("\\d+x\\d+", "600x900");
            out.put(new JSONObject().put("t", o.getJSONObject("im:name").getString("label")).put("i", img));
        }
        return out.length() > 0 ? out.toString() : null;
    }

    /** The film's own wide (landscape) image: Rotten Tomatoes page "iconic" still, else JustWatch backdrop. "" if none. Cached. */
    static String wide(Context ctx, Item it) {
        SharedPreferences p = Prefs.get(ctx);
        String key = "wide_" + Integer.toHexString((it.title + it.url).hashCode());
        String c = p.getString(key, null);
        if (c != null) return c;
        String found = null;
        try { found = rtIconic(it.url); } catch (Exception ignored) { }
        if (found == null) try { found = jwBackdrop(it.title); } catch (Exception ignored) { }
        if (found != null || isOnline()) p.edit().putString(key, found == null ? "" : found).apply();
        return found == null ? "" : found;
    }

    private static boolean online = true;
    private static boolean isOnline() { return online; }

    private static String rtIconic(String pageUrl) throws Exception {
        if (pageUrl == null || pageUrl.isEmpty()) return null;
        HttpURLConnection c = (HttpURLConnection) new URL(pageUrl).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
        String html;
        try { html = read(c.getInputStream()); } catch (Exception e) { online = false; throw e; }
        online = true;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<rt-img[^>]*slot=\"iconic\"[^>]*>|<img[^>]*slot=\"iconic\"[^>]*>").matcher(html);
        if (!m.find()) return null;
        java.util.regex.Matcher src = java.util.regex.Pattern.compile("src=\"([^\"]+)\"").matcher(m.group());
        if (!src.find()) return null;
        String img = src.group(1).replace("&amp;", "&");
        int v2 = img.indexOf("/v2/");
        if (v2 > 0 && img.startsWith("http", v2 + 4)) img = img.substring(v2 + 4);
        return img.startsWith("http") ? img : null;
    }

    private static String jwBackdrop(String title) throws Exception {
        String q = "query S($country: Country!, $language: Language!, $first: Int!, $filter: TitleFilter) {"
                + " popularTitles(country: $country, first: $first, filter: $filter) { edges { node {"
                + " content(country: $country, language: $language) { title backdrops { backdropUrl } } } } } }";
        JSONObject filter = new JSONObject().put("searchQuery", title).put("objectTypes", new JSONArray().put("MOVIE"));
        JSONObject vars = new JSONObject().put("country", "US").put("language", "en").put("first", 3).put("filter", filter);
        JSONObject body = new JSONObject().put("query", q).put("variables", vars);
        HttpURLConnection c = (HttpURLConnection) new URL("https://apis.justwatch.com/graphql").openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AymanCar");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        if (c.getResponseCode() != 200) return null;
        JSONArray edges = new JSONObject(read(c.getInputStream())).getJSONObject("data").getJSONObject("popularTitles").getJSONArray("edges");
        for (int i = 0; i < edges.length(); i++) {
            JSONObject ct = edges.getJSONObject(i).getJSONObject("node").getJSONObject("content");
            if (!ct.optString("title").equalsIgnoreCase(title) && i > 0) continue;
            JSONArray bd = ct.optJSONArray("backdrops");
            if (bd != null && bd.length() > 0) return jwImage(bd.getJSONObject(0).optString("backdropUrl", null), "s1440");
        }
        return null;
    }

    /** Downloads (once) and returns a screen-sized bitmap; works offline after the first time. */
    static Bitmap image(Context ctx, String url) { return image(ctx, url, 700); }

    static Bitmap image(Context ctx, String url, int maxW) {
        File f = new File(ctx.getCacheDir(), "sugg_" + Integer.toHexString(url.hashCode()) + ".jpg");
        if (!f.exists()) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AymanCar");
                byte[] data;
                try (InputStream in = c.getInputStream()) { data = readBytes(in); }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                int s = 1;
                while (o.outWidth / (s * 2) >= maxW) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (b == null) return null;
                try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 85, out); }
                return b;
            } catch (Exception e) { return null; }
        }
        return BitmapFactory.decodeFile(f.getAbsolutePath());
    }

    private static String read(InputStream in) throws Exception {
        return new String(readBytes(in), "UTF-8");
    }

    private static byte[] readBytes(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
