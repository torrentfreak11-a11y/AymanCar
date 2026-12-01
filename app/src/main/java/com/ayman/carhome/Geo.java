package com.ayman.carhome;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns whatever Google Maps (or WhatsApp, a message...) shares into decimal degrees "lat, lng". */
final class Geo {

    private Geo() {}

    private static final String NUM = "(-?\\d{1,3}\\.\\d+)";
    private static final Pattern P_3D4D = Pattern.compile("!3d" + NUM + "!4d" + NUM);
    private static final Pattern P_PARAM = Pattern.compile("[?&](?:q|query|ll|sll|daddr|destination|center|loc)=(?:loc:)?" + NUM + "\\s*(?:,|%2C)\\s*\\+?" + NUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern P_AT = Pattern.compile("@" + NUM + "," + NUM);
    private static final Pattern P_DMS = Pattern.compile(
            "(\\d{1,3})\\s*[°º]\\s*(\\d{1,2})\\s*['’′]\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*[\"”″]?\\s*([NS])[\\s,]+" +
            "(\\d{1,3})\\s*[°º]\\s*(\\d{1,2})\\s*['’′]\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*[\"”″]?\\s*([EW])", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_DMM = Pattern.compile(
            "(\\d{1,3})\\s*[°º]\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*['’′]\\s*([NS])[\\s,]+(\\d{1,3})\\s*[°º]\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*['’′]\\s*([EW])", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_DD = Pattern.compile("(?<![\\d.])" + NUM + "\\s*,\\s*" + NUM + "(?![\\d.])");
    private static final Pattern P_PLUS = Pattern.compile("(?<![A-Z0-9])([23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{0,3})(?![A-Z0-9])", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_URL = Pattern.compile("https?://\\S+");

    /** Offline parsing. Returns {lat, lng} or null. refLat/refLng are used for short plus codes like "PQXH+VH". */
    static double[] parse(String text, double refLat, double refLng) {
        if (text == null) return null;
        String t = text;
        try { t = URLDecoder.decode(text.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) { }
        Matcher m;
        if ((m = P_3D4D.matcher(t)).find()) return ok(m.group(1), m.group(2));
        if ((m = P_PLACE_PARAM.matcher(t)).find()) return ok(m.group(1), m.group(2));
        if ((t.contains("/place/") || t.contains("/search/")) && (m = P_AT.matcher(t)).find()) return ok(m.group(1), m.group(2));
        if ((m = P_DMS.matcher(t)).find()) {
            double la = dms(m.group(1), m.group(2), m.group(3), m.group(4));
            double lo = dms(m.group(5), m.group(6), m.group(7), m.group(8));
            return valid(la, lo);
        }
        if ((m = P_DMM.matcher(t)).find()) {
            double la = Double.parseDouble(m.group(1)) + Double.parseDouble(m.group(2)) / 60.0;
            double lo = Double.parseDouble(m.group(4)) + Double.parseDouble(m.group(5)) / 60.0;
            if (m.group(3).equalsIgnoreCase("S")) la = -la;
            if (m.group(6).equalsIgnoreCase("W")) lo = -lo;
            return valid(la, lo);
        }
        // plain numbers, but not inside a link (e.g. a short link id)
        String noUrls = P_URL.matcher(t).replaceAll(" ");
        if ((m = P_DD.matcher(noUrls)).find()) return ok(m.group(1), m.group(2));
        if ((m = P_PLUS.matcher(noUrls)).find()) {
            try { return OLC.decode(m.group(1).toUpperCase(Locale.US), refLat, refLng); } catch (Exception ignored) { }
        }
        return null;
    }

    static String firstUrl(String text) {
        if (text == null) return null;
        Matcher m = P_URL.matcher(text);
        return m.find() ? m.group() : null;
    }

    /** Text query found in a Google Maps link (q=Place+Name,+Address), for geocoding when the link has no numbers. */
    static String lastQuery;

    /** Only the coordinate forms that appear inside Google Maps links — never loose numbers from a web page. */
    static double[] parseUrl(String url) {
        String t = url;
        try { t = URLDecoder.decode(url.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) { }
        Matcher m;
        if ((m = P_3D4D.matcher(t)).find()) return ok(m.group(1), m.group(2));
        // only parameters that mean "this place" — never ll/sll/center, which are just where the map is looking
        if ((m = P_PLACE_PARAM.matcher(t)).find()) return ok(m.group(1), m.group(2));
        if ((t.contains("/place/") || t.contains("/search/")) && (m = P_AT.matcher(t)).find()) return ok(m.group(1), m.group(2));
        return null;
    }

    private static final Pattern P_PLACE_PARAM = Pattern.compile("[?&](?:q|query|daddr|destination)=(?:loc:)?" + NUM + "\\s*(?:,|%2C)\\s*\\+?" + NUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern P_QTEXT = Pattern.compile("[?&]q=([^&]+)");
    private static final Pattern P_MARKER = Pattern.compile("markers=" + NUM + "(?:%2C|,)" + NUM);
    private static final Pattern P_CENTER = Pattern.compile("staticmap\\?center=" + NUM + "(?:%2C|,)" + NUM);

    /**
     * Needs internet: follows a short link (maps.app.goo.gl/...) to the full Google Maps link.
     * Takes coordinates only from the link itself or from the place's own map marker — never guesses.
     * Returns {lat, lng} or null (then lastQuery may hold the place name for geocoding).
     */
    static double[] resolve(String url) throws Exception {
        lastQuery = null;
        String cur = url;
        for (int i = 0; i < 8 && cur != null; i++) {
            double[] p = parseUrl(cur);
            if (p != null) return p;
            Matcher qm = P_QTEXT.matcher(cur);
            if (qm.find()) {
                try { lastQuery = URLDecoder.decode(qm.group(1), "UTF-8"); } catch (Exception ignored) { }
            }
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36");
            c.setRequestProperty("Accept-Language", "en");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) return null;
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            StringBuilder b = new StringBuilder();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) > 0 && total < 600_000) { b.append(new String(buf, 0, n, StandardCharsets.UTF_8)); total += n; }
            }
            c.disconnect();
            String html = b.toString().replace("\\u0026", "&").replace("\u0026", "&").replace("&amp;", "&");
            Matcher m = P_MARKER.matcher(html);
            if (m.find()) return ok(m.group(1), m.group(2));
            return null;
        }
        return null;
    }

    /** A search result: name, address, coordinates, where it came from. */
    static final class Place {
        final String name, address, source;
        final double lat, lng;
        Place(String name, String address, double lat, double lng, String source) {
            this.name = name; this.address = address; this.lat = lat; this.lng = lng; this.source = source;
        }
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "AymanCar/1.8 (personal car dashboard)");
        c.setRequestProperty("Accept-Language", "en,ar");
        StringBuilder b = new StringBuilder();
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.append(new String(buf, 0, n, StandardCharsets.UTF_8));
        }
        c.disconnect();
        return b.toString();
    }

    /** Open-source search (OpenStreetMap: Photon + Nominatim), biased to places near you. Needs internet. */
    static java.util.List<Place> searchOsm(String query, double lat, double lng) {
        java.util.List<Place> out = new java.util.ArrayList<>();
        String q;
        try { q = java.net.URLEncoder.encode(query, "UTF-8"); } catch (Exception e) { return out; }
        try {
            org.json.JSONArray f = new org.json.JSONObject(get(String.format(Locale.US,
                    "https://photon.komoot.io/api/?q=%s&lat=%.5f&lon=%.5f&limit=6", q, lat, lng))).getJSONArray("features");
            for (int i = 0; i < f.length(); i++) {
                org.json.JSONObject o = f.getJSONObject(i);
                org.json.JSONArray co = o.getJSONObject("geometry").getJSONArray("coordinates");
                org.json.JSONObject pr = o.getJSONObject("properties");
                String addr = join(pr.optString("street"), pr.optString("district"), pr.optString("city"));
                out.add(new Place(pr.optString("name", query), addr, co.getDouble(1), co.getDouble(0), "OpenStreetMap"));
            }
        } catch (Exception ignored) { }
        try {
            String box = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", lng - 0.6, lat + 0.6, lng + 0.6, lat - 0.6);
            org.json.JSONArray a = new org.json.JSONArray(get("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=" + q + "&viewbox=" + box));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                String disp = o.optString("display_name");
                String name = o.optString("name", "");
                if (name.isEmpty()) name = disp.split(",")[0];
                out.add(new Place(name, disp, Double.parseDouble(o.getString("lat")), Double.parseDouble(o.getString("lon")), "OpenStreetMap"));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) if (p != null && !p.isEmpty()) { if (b.length() > 0) b.append(", "); b.append(p); }
        return b.toString();
    }

    /** Great-circle distance in km. */
    static double km(double[] a, double[] b) {
        double r = 6371, dLa = Math.toRadians(b[0] - a[0]), dLo = Math.toRadians(b[1] - a[1]);
        double h = Math.sin(dLa / 2) * Math.sin(dLa / 2) + Math.cos(Math.toRadians(a[0])) * Math.cos(Math.toRadians(b[0])) * Math.sin(dLo / 2) * Math.sin(dLo / 2);
        return 2 * r * Math.asin(Math.sqrt(h));
    }

    static String format(double[] p) {
        return String.format(Locale.US, "%.6f, %.6f", p[0], p[1]);
    }

    private static double dms(String d, String m, String s, String hemi) {
        double v = Double.parseDouble(d) + Double.parseDouble(m) / 60.0 + Double.parseDouble(s) / 3600.0;
        return hemi.equalsIgnoreCase("S") || hemi.equalsIgnoreCase("W") ? -v : v;
    }

    private static double[] ok(String a, String b) {
        try { return valid(Double.parseDouble(a), Double.parseDouble(b)); } catch (NumberFormatException e) { return null; }
    }

    private static double[] valid(double la, double lo) {
        if (la < -90 || la > 90 || lo < -180 || lo > 180) return null;
        if (la == 0 && lo == 0) return null;
        return new double[]{la, lo};
    }

    /** Minimal Open Location Code (plus code) decoder, works offline. */
    static final class OLC {
        private static final String A = "23456789CFGHJMPQRVWX";
        private static final double[] PAIR_RES = {20.0, 1.0, 0.05, 0.0025, 0.000125};

        static double[] decode(String code, double refLat, double refLng) {
            code = code.toUpperCase(Locale.US);
            int plus = code.indexOf('+');
            if (plus >= 8) return center(code);
            // short code: borrow the missing leading digits from a nearby reference point
            int pad = 8 - plus;
            double res = Math.pow(20, 2 - (pad / 2));
            double half = res / 2;
            String full = encode(refLat, refLng).substring(0, pad) + code;
            double[] p = center(full);
            if (p[0] - refLat > half) p[0] -= res; else if (refLat - p[0] > half) p[0] += res;
            if (p[1] - refLng > half) p[1] -= res; else if (refLng - p[1] > half) p[1] += res;
            return p;
        }

        private static double[] center(String code) {
            String c = code.replace("+", "").replace("0", "");
            double lat = -90, lng = -180, latRes = 0, lngRes = 0;
            int pairs = Math.min(c.length(), 10);
            for (int i = 0; i < pairs; i += 2) {
                double r = PAIR_RES[i / 2];
                lat += A.indexOf(c.charAt(i)) * r;
                if (i + 1 < pairs) lng += A.indexOf(c.charAt(i + 1)) * r;
                latRes = r;
                lngRes = r;
            }
            for (int i = 10; i < c.length(); i++) {
                int d = A.indexOf(c.charAt(i));
                latRes /= 5;
                lngRes /= 4;
                lat += (d / 4) * latRes;
                lng += (d % 4) * lngRes;
            }
            return new double[]{lat + latRes / 2, lng + lngRes / 2};
        }

        private static String encode(double lat, double lng) {
            lat = Math.max(-90, Math.min(89.9999999, lat)) + 90;
            lng = ((lng + 180) % 360 + 360) % 360;
            StringBuilder b = new StringBuilder();
            for (double r : PAIR_RES) {
                int dl = (int) Math.floor(lat / r), dg = (int) Math.floor(lng / r);
                lat -= dl * r;
                lng -= dg * r;
                b.append(A.charAt(dl)).append(A.charAt(dg));
                if (b.length() == 8) b.append('+');
            }
            return b.toString();
        }

    }
}
