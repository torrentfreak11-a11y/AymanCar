package com.ayman.carhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.MediaStore;
import android.util.DisplayMetrics;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Screen recording for the demo tour without root: Android's own screen-capture permission
 * ("Start recording?") + MediaRecorder. The video is saved to Movies/DriveDash so the PC can see it over USB.
 */
public class RecService extends Service {
    static volatile boolean recording;
    static final StringBuilder log = new StringBuilder();

    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private File out;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("rec", "Demo recording", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "rec").setContentTitle("Recording the demo tour")
                .setSmallIcon(android.R.drawable.presence_video_online).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(7, n);
        try {
            int code = intent.getIntExtra("code", 0);
            Intent data = intent.getParcelableExtra("data");
            MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
            projection = mpm.getMediaProjection(code, data);
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { recording = false; }
            }, null);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = 1920, h = Math.round(1920f * Math.min(dm.widthPixels, dm.heightPixels) / Math.max(dm.widthPixels, dm.heightPixels));
            h -= h % 16;
            out = new File(getExternalFilesDir(null), "tour.mp4");
            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(w, h);
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(14_000_000);
            recorder.setOutputFile(out.getAbsolutePath());
            recorder.prepare();
            display = projection.createVirtualDisplay("demo", w, h, dm.densityDpi * w / Math.max(dm.widthPixels, dm.heightPixels),
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
            recorder.start();
            recording = true;
            log.append("recording ").append(w).append('x').append(h).append('\n');
        } catch (Exception e) {
            log.append("record failed: ").append(e).append('\n');
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        recording = false;
        try { if (recorder != null) { recorder.stop(); recorder.release(); } } catch (Exception e) { log.append("stop: ").append(e).append('\n'); }
        try { if (display != null) display.release(); } catch (Exception ignored) { }
        try { if (projection != null) projection.stop(); } catch (Exception ignored) { }
        // copy into Movies/DriveDash (visible on the PC over USB)
        if (out != null && out.exists() && out.length() > 0) {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, "DriveDash_tour_" + System.currentTimeMillis() / 1000 + ".mp4");
                v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DriveDash");
                Uri u = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                try (InputStream in = new FileInputStream(out); OutputStream os = getContentResolver().openOutputStream(u)) {
                    byte[] b = new byte[1 << 16];
                    int k;
                    while ((k = in.read(b)) > 0) os.write(b, 0, k);
                }
                log.append("saved Movies/DriveDash (").append(out.length() / 1024 / 1024).append(" MB)\n");
            } catch (Exception e) { log.append("save failed: ").append(e).append('\n'); }
        } else log.append("no video file\n");
        super.onDestroy();
    }
}
