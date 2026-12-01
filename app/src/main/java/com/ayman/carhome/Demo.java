package com.ayman.carhome;

import android.content.Context;
import android.graphics.Bitmap;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Demo tour for promo videos: while it runs, every personal detail is swapped for generic ones
 * (name, car, plate, contacts, missed call) and the screen is recorded + captured with root
 * into /sdcard/DriveDash/. Nothing is saved over the real settings.
 */
final class Demo {
    static volatile boolean on;
    static int car;                 // index into CARS while the tour runs
    static final Bitmap[] carImg = new Bitmap[10];

    static final String NAME = "Alex";
    static final String[] PEOPLE = {"Sara", "Omar", "Mom", "Dad", "Lina", "Youssef", "Noor", "Karim", "Maya", "Adam", "Hana", "Ziad"};

    /** {Wikipedia article, name on the card, nickname} — photos come from Wikipedia / Wikimedia Commons. */
    static final String[][] CARS = {
            {"Toyota_Camry", "TOYOTA CAMRY", "Silver Arrow"},
            {"Hyundai_Elantra", "HYUNDAI ELANTRA", "Blue Bird"},
            {"Nissan_Patrol", "NISSAN PATROL", "Desert King"},
            {"Ford_Mustang", "FORD MUSTANG", "Wild Horse"},
            {"Toyota_Land_Cruiser", "LAND CRUISER", "The Beast"},
            {"Kia_Sportage", "KIA SPORTAGE", "City Cub"},
            {"Mercedes-Benz_S-Class", "MERCEDES S-CLASS", "Black Pearl"},
            {"Tesla_Model_3", "TESLA MODEL 3", "Sparky"},
            {"Chevrolet_Tahoe", "CHEVROLET TAHOE", "Big Ben"},
            {"Honda_Accord", "HONDA ACCORD", "Smooth One"},
    };

    private Demo() {}

    /** Download the car photos once (call off the main thread). */
    static void prepare(Context ctx) {
        for (int i = 0; i < CARS.length; i++) {
            if (carImg[i] != null) continue;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://en.wikipedia.org/api/rest_v1/page/summary/" + CARS[i][0]).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                c.setRequestProperty("User-Agent", "DriveDash/3.0 (demo tour)");
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                }
                JSONObject o = new JSONObject(bo.toString("UTF-8"));
                String url = null;
                JSONObject th = o.optJSONObject("thumbnail");
                if (th != null) url = th.optString("source", null);
                if (url != null) url = url.replaceAll("/\\d+px-", "/1000px-");
                else if (o.optJSONObject("originalimage") != null) url = o.getJSONObject("originalimage").optString("source", null);
                if (url != null) carImg[i] = Suggest.image(ctx, url, 1000);
            } catch (Exception ignored) { }
        }
    }

    static void su(String cmd) {
        try { Runtime.getRuntime().exec(new String[]{"su", "-c", cmd}); } catch (Exception ignored) { }
    }

    static void suWait(String cmd) {
        try { Runtime.getRuntime().exec(new String[]{"su", "-c", cmd}).waitFor(); } catch (Exception ignored) { }
    }

    static final StringBuilder log = new StringBuilder();

    static String suOut(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd + " 2>&1"});
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String l; while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            p.waitFor();
            return sb.toString().trim();
        } catch (Exception e) { return "su failed: " + e.getMessage(); }
    }

    static final String DIR = "/sdcard/DriveDash";

    /** Full-resolution screenshot into /sdcard/DriveDash/ (run off the main thread); made visible to the PC (MTP). */
    static void shot(Context ctx, String name) {
        String f = DIR + "/" + name + ".png";
        String out = suOut("screencap -p " + f + " && chmod 666 " + f + " && ls -l " + f);
        log.append(name).append(": ").append(out).append('\n');
        android.media.MediaScannerConnection.scanFile(ctx, new String[]{f}, new String[]{"image/png"}, null);
    }
}
