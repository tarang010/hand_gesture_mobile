package org.twiliom.gesture;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.util.Size;
import android.view.KeyEvent;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.Delegate;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.*;

public class GestureService extends LifecycleService {
    // Number of consecutive frames a pose must hold before it counts.
    private static final int STABLE = 2;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private HandLandmarker landmarker;
    private ProcessCameraProvider provider;
    private PowerManager.WakeLock wake;

    private String candidate = "", pose = "";
    private int frames;
    private long since, lastScroll;
    private float anchor = -1, aspect = 1;
    private boolean fired;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("g", "Gesture tracking",
                NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, "g")
                .setContentTitle("Twiliom gesture tracking is on")
                .setSmallIcon(android.R.drawable.ic_menu_camera).build();
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, 64); // 64 = camera type
        else startForeground(1, n);
        wake = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "twiliom:track");
        wake.acquire();
        try (InputStream in = getAssets().open("hand_landmarker.task")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[65536];
            for (int r; (r = in.read(chunk)) > 0; ) out.write(chunk, 0, r);
            byte[] bytes = out.toByteArray();
            landmarker = buildLandmarker(bytes, Delegate.GPU);
            if (landmarker == null) landmarker = buildLandmarker(bytes, Delegate.CPU);
            if (landmarker == null) { stopSelf(); return; }
        } catch (Exception e) {
            android.util.Log.e("Twiliom", "model load failed", e);
            stopSelf();
            return;
        }
        final ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                provider = future.get();
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setTargetResolution(new Size(480, 640)) // small = fast
                        .build();
                analysis.setAnalyzer(worker, this::analyze);
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
            } catch (Exception e) {
                android.util.Log.e("Twiliom", "camera failed", e);
                stopSelf();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private HandLandmarker buildLandmarker(byte[] bytes, Delegate delegate) {
        try {
            ByteBuffer model = ByteBuffer.allocateDirect(bytes.length);
            model.put(bytes).rewind();
            return HandLandmarker.createFromOptions(this,
                    HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder()
                            .setModelAssetBuffer(model).setDelegate(delegate).build())
                    .setRunningMode(RunningMode.VIDEO)
                    .setNumHands(1)
                    .setMinHandDetectionConfidence(0.6f)
                    .setMinHandPresenceConfidence(0.6f)
                    .setMinTrackingConfidence(0.6f)
                    .build());
        } catch (Throwable t) {
            android.util.Log.e("Twiliom", "landmarker (" + delegate + ") failed", t);
            return null;
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        super.onStartCommand(intent, flags, id);
        return START_STICKY;
    }

    private void analyze(ImageProxy image) {
        try {
            Bitmap b = image.toBitmap();
            int rot = image.getImageInfo().getRotationDegrees();
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            }
            aspect = (float) b.getWidth() / b.getHeight();
            List<List<NormalizedLandmark>> hands = landmarker.detectForVideo(
                    new BitmapImageBuilder(b).build(), SystemClock.uptimeMillis()).landmarks();
            handle(hands.isEmpty() ? null : hands.get(0));
        } catch (Throwable t) {
            android.util.Log.e("Twiliom", "analyze failed", t);
        } finally {
            image.close();
        }
    }

    private double dist(List<NormalizedLandmark> p, int a, int b) {
        return Math.hypot((p.get(a).x() - p.get(b).x()) * aspect, p.get(a).y() - p.get(b).y());
    }

    /** Returns one of: scroll, bright, vol, five, pinch, thumb, or "". */
    private String classify(List<NormalizedLandmark> p) {
        if (p == null) return "";
        boolean[] up = new boolean[4]; // index, middle, ring, pinky extended
        for (int i = 0; i < 4; i++) up[i] = dist(p, 8 + 4 * i, 0) > dist(p, 6 + 4 * i, 0) * 1.15;
        int count = 0;
        for (boolean b : up) if (b) count++;
        double palm = dist(p, 0, 9);
        boolean thumbOut = dist(p, 4, 17) > dist(p, 3, 17) * 1.1;
        if (count == 4 && thumbOut) return "five";                                  // open hand
        if (count == 0 && thumbOut && p.get(4).y() < p.get(0).y() - 0.15f) return "thumb"; // thumbs up
        if (count <= 1 && dist(p, 4, 8) < palm * 0.4 && dist(p, 8, 0) > palm * 1.0) return "pinch";
        if (count == 1 && up[0]) return "scroll";                                   // index only
        if (count == 2 && up[0] && up[1]) return "bright";                          // index + middle
        if (count == 3 && up[0] && up[1] && up[2]) return "vol";                    // + ring
        return "";
    }

    private void handle(List<NormalizedLandmark> p) {
        String raw = classify(p);
        long now = SystemClock.uptimeMillis();
        frames = raw.equals(candidate) ? frames + 1 : 1;
        candidate = raw;
        if (frames == STABLE && !raw.equals(pose)) {
            pose = raw; since = now; fired = false; anchor = -1;
        }
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !getSystemService(PowerManager.class).isInteractive();
        GestureAccessibilityService act = GestureAccessibilityService.instance;

        // One-shot gestures: fire once per pose.
        if (!fired && !locked) {
            if (pose.equals("pinch")) {
                if (act != null) act.lockScreen();
                fired = true;
            } else if (pose.equals("thumb")) {
                if (act != null) act.screenshot();
                fired = true;
            } else if (pose.equals("five") && now - since > 250) {
                AudioManager audio = getSystemService(AudioManager.class);
                for (int a : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
                    audio.dispatchMediaKeyEvent(new KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                fired = true;
            }
        }

        if (p == null || locked || !pose.equals(raw)) return;

        // Continuous gestures: react to vertical motion of the index fingertip.
        if (pose.equals("vol") || pose.equals("bright") || pose.equals("scroll")) {
            float y = p.get(8).y();
            if (anchor < 0) { anchor = y; return; }
            float step = pose.equals("scroll") ? 0.08f : 0.06f;
            if (Math.abs(anchor - y) >= step) {
                boolean up = y < anchor;
                if (pose.equals("vol"))
                    getSystemService(AudioManager.class).adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                            AudioManager.FLAG_SHOW_UI);
                else if (pose.equals("bright")) brightness(up ? 20 : -20);
                else if (now - lastScroll > 150) {
                    if (act != null) act.scroll(up);
                    lastScroll = now;
                }
                anchor = y;
            }
        }
    }

    private void brightness(int delta) {
        if (!Settings.System.canWrite(this)) return;
        int now = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                Math.max(5, Math.min(255, now + delta)));
    }

    @Override
    public void onDestroy() {
        if (provider != null) provider.unbindAll();
        worker.execute(() -> { if (landmarker != null) landmarker.close(); });
        worker.shutdown();
        if (wake != null && wake.isHeld()) wake.release();
        super.onDestroy();
    }
}
