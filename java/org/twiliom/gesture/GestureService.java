package org.twiliom.gesture;

import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.KeyEvent;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.*;

public class GestureService extends LifecycleService {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private HandLandmarker landmarker;
    private ProcessCameraProvider provider;
    private PowerManager.WakeLock wake;

    private String candidate = "", pose = "";
    private int frames, pinches;
    private long since, lastPinch;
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
            ByteBuffer model = ByteBuffer.allocateDirect(out.size());
            model.put(out.toByteArray()).rewind();
            landmarker = HandLandmarker.createFromOptions(this,
                    HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(model).build())
                    .setRunningMode(RunningMode.VIDEO).setNumHands(1).build());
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
                        .build();
                analysis.setAnalyzer(worker, this::analyze);
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
            } catch (Exception e) {
                android.util.Log.e("Twiliom", "camera failed", e);
                stopSelf();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        super.onStartCommand(intent, flags, id);
        return START_STICKY;
    }

    private void analyze(ImageProxy image) {
        try {
            Bitmap b = image.toBitmap();
            Matrix m = new Matrix();
            m.postRotate(image.getImageInfo().getRotationDegrees());
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            aspect = (float) b.getWidth() / b.getHeight();
            List<List<NormalizedLandmark>> hands = landmarker.detectForVideo(
                    new BitmapImageBuilder(b).build(), SystemClock.uptimeMillis()).landmarks();
            handle(hands.isEmpty() ? null : hands.get(0));
        } finally {
            image.close();
        }
    }

    private double dist(List<NormalizedLandmark> p, int a, int b) {
        return Math.hypot((p.get(a).x() - p.get(b).x()) * aspect, p.get(a).y() - p.get(b).y());
    }

    private String classify(List<NormalizedLandmark> p) {
        if (p == null) return "";
        boolean[] up = new boolean[4];
        for (int i = 0; i < 4; i++) up[i] = dist(p, 8 + 4 * i, 0) > dist(p, 6 + 4 * i, 0) * 1.15;
        double palm = dist(p, 0, 9), limit = pose.equals("pinch") ? 0.45 : 0.28;
        if (dist(p, 4, 8) < palm * limit && dist(p, 8, 0) > palm * 1.15) return "pinch";
        if (up[0] && up[1] && up[2] && up[3] && dist(p, 4, 17) > dist(p, 3, 17) * 1.15) return "five";
        if (up[0] && !up[2] && !up[3]) return up[1] ? "two" : "one";
        return "";
    }

    private void handle(List<NormalizedLandmark> p) {
        String raw = classify(p);
        long now = SystemClock.uptimeMillis();
        frames = raw.equals(candidate) ? frames + 1 : 1;
        candidate = raw;
        if (frames >= 3 && !raw.equals(pose)) {
            pose = raw; since = now; fired = false; anchor = -1;
            if (pose.equals("pinch")) { pinches++; lastPinch = now; }
        }
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !getSystemService(PowerManager.class).isInteractive();
        if (pinches > 0 && !pose.equals("pinch") && (pinches >= 2 || now - lastPinch > 1200)) {
            if (pinches == 1 && !locked) getSystemService(DevicePolicyManager.class).lockNow();
            else if (pinches >= 2 && locked)
                startActivity(new Intent(this, UnlockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            pinches = 0;
        }
        if (p == null || locked || !pose.equals(raw)) return;
        AudioManager audio = getSystemService(AudioManager.class);
        if (pose.equals("one") || pose.equals("two")) {
            float y = p.get(8).y();
            if (anchor < 0) anchor = y;
            else if (Math.abs(anchor - y) >= 0.05f) {
                boolean up = y < anchor;
                if (pose.equals("one"))
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                            up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                            AudioManager.FLAG_SHOW_UI);
                else brightness(up ? 20 : -20);
                anchor = y;
            }
        } else if (pose.equals("five") && !fired && now - since > 600) {
            for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
                audio.dispatchMediaKeyEvent(new KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
            fired = true;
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
