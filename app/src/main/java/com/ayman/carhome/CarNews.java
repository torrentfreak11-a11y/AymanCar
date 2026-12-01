package com.ayman.carhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Car news for the 4th swipe page, from public RSS feeds (Motor1 global + Middle East, Carscoops, Car and Driver).
 * Sorted into: latest news, new releases (reveals / debuts / launches), this year's models, next year's models.
 * Cached so it still shows offline; refreshed at most every 30 minutes.
 */
final class CarNews {

    static final class Item {
        final String title, img, link, source;
        Item(String title, String img, String link, String source) { this.title = title; this.img = img; this.link = link; this.source = source; }
    }

    static final int NEWS = 0, RELEASES = 1, THIS_YEAR = 2, NEXT_YEAR = 3;

    private static final String[][] FEEDS = {
            {"https://www.motor1.com/rss/news/all/", "Motor1"},
            {"https://me.motor1.com/rss/news/all/", "Motor1 Middle East"},
            {"https://www.carscoops.com/feed/", "Carscoops"},
            {"https://www.caranddriver.com/rss/all.xml/", "Car and Driver"},
    };
    private static final long MAX_AGE = 30L * 60 * 1000;
    private static final Pattern RELEASE = Pattern.compile(
            "(?i)\\b(reveal|revealed|debut|debuts|unveil|unveiled|launch|launched|launches|first look|officially|introduced|new-generation|next-gen|all-new|world premiere|teased|teases|arrives|كشف|تكشف|إطلاق|تطلق|الجديدة|رسمياً|رسميا)");

    private CarNews() {}

    /** Four lists (news, releases, this year, next year), each in a new random order. allowNet=false: saved items only. */
    static List<List<Item>> load(Context ctx, boolean allowNet) {
        SharedPreferences p = Prefs.get(ctx);
        String cached = p.getString("carnews", null);
        long at = p.getLong("carnews_at", 0);
        List<Item> all;
        if (cached != null && (!allowNet || System.currentTimeMillis() - at < MAX_AGE)) all = parse(cached);
        else if (!allowNet) all = new ArrayList<>();
        else {
            JSONArray a = new JSONArray();
            HashSet<String> seen = new HashSet<>();
            for (String[] f : FEEDS) {
                try { fetch(f[0], f[1], a, seen); } catch (Exception ignored) { }
            }
            if (a.length() > 0) {
                p.edit().putString("carnews", a.toString()).putLong("carnews_at", System.currentTimeMillis()).apply();
                all = parse(a.toString());
            } else all = cached != null ? parse(cached) : new ArrayList<>();
        }
        int y = Calendar.getInstance().get(Calendar.YEAR);
        List<List<Item>> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) out.add(new ArrayList<>());
        for (Item it : all) {
            out.get(NEWS).add(it);
            if (RELEASE.matcher(it.title).find()) out.get(RELEASES).add(it);
            if (it.title.contains(String.valueOf(y))) out.get(THIS_YEAR).add(it);
            if (it.title.contains(String.valueOf(y + 1)) || it.title.contains(String.valueOf(y + 2))) out.get(NEXT_YEAR).add(it);
        }
        for (List<Item> l : out) Collections.shuffle(l);
        return out;
    }

    private static List<Item> parse(String json) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Item(o.getString("t"), o.getString("i"), o.optString("l"), o.optString("s")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static final Pattern IMG = Pattern.compile("<img[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    private static void fetch(String url, String source, JSONArray into, HashSet<String> seen) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
        if (c.getResponseCode() != 200) return;
        try (InputStream in = c.getInputStream()) {
            XmlPullParser x = Xml.newPullParser();
            x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            x.setInput(in, null);
            String title = null, link = null, img = null, html = null;
            boolean inItem = false;
            int count = 0;
            for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT && count < 40; ev = x.next()) {
                if (ev == XmlPullParser.START_TAG) {
                    String n = x.getName().toLowerCase(Locale.US);
                    if (n.equals("item") || n.equals("entry")) { inItem = true; title = link = img = html = null; continue; }
                    if (!inItem) continue;
                    switch (n) {
                        case "title": title = text(x); break;
                        case "link":
                            String href = x.getAttributeValue(null, "href");
                            link = href != null ? href : text(x);
                            break;
                        case "enclosure": case "media:content": case "media:thumbnail":
                            String u = x.getAttributeValue(null, "url");
                            String type = x.getAttributeValue(null, "type");
                            if (u != null && (type == null || type.startsWith("image")) && img == null) img = u;
                            break;
                        case "description": case "content:encoded": case "content": case "summary":
                            String h = text(x);
                            if (html == null || (h != null && h.contains("<img"))) html = h;
                            break;
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    String n = x.getName().toLowerCase(Locale.US);
                    if ((n.equals("item") || n.equals("entry")) && inItem) {
                        inItem = false;
                        if (img == null && html != null) {
                            Matcher m = IMG.matcher(html);
                            if (m.find()) img = m.group(1);
                        }
                        if (title == null || img == null) continue;
                        title = android.text.Html.fromHtml(title, 0).toString().trim();
                        if (!seen.add(title.toLowerCase(Locale.US))) continue;
                        into.put(new JSONObject().put("t", title).put("i", img.replace("&amp;", "&"))
                                .put("l", link == null ? "" : link.trim()).put("s", source));
                        count++;
                    }
                }
            }
        }
    }

    private static String text(XmlPullParser x) throws Exception {
        StringBuilder sb = new StringBuilder();
        int depth = 1;
        while (depth > 0) {
            int ev = x.next();
            if (ev == XmlPullParser.TEXT || ev == XmlPullParser.CDSECT) sb.append(x.getText());
            else if (ev == XmlPullParser.START_TAG) depth++;
            else if (ev == XmlPullParser.END_TAG) depth--;
            else if (ev == XmlPullParser.END_DOCUMENT) break;
        }
        return sb.toString();
    }
}
