package local.ripple.wallpaper;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import java.io.IOException;

public final class RippleWallpaperService extends WallpaperService {
    @Override public Engine onCreateEngine() {
        return new RippleEngine();
    }

    private final class RippleEngine extends Engine {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable frame = this::update;
        private final RippleRenderer renderer = new RippleRenderer();
        private final KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        private final PowerManager power = getSystemService(PowerManager.class);
        private boolean receiverRegistered;
        private boolean visible;
        private boolean surfaceReady;
        private boolean waitingForUnlock;
        private boolean imageChanged = true;
        private boolean previewPlayed;
        private long animationStart;
        private int animationDurationMs;
        private RippleSettings.Effect effect = RippleSettings.Effect.RIPPLE;
        private long unlockTime;
        private float drawn = -1f;

        private final BroadcastReceiver events = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (WallpaperPhotos.CHANGED.equals(action)) {
                    imageChanged = true;
                } else if (!isPreview()) {
                    if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        waitingForUnlock = true;
                        animationStart = 0;
                        unlockTime = 0;
                    } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                        unlockTime = SystemClock.uptimeMillis();
                    }
                }
                schedule(0);
            }
        };

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(WallpaperPhotos.CHANGED);
            registerReceiver(events, filter, Context.RECEIVER_NOT_EXPORTED);
            receiverRegistered = true;
            setTouchEventsEnabled(isPreview());
            waitingForUnlock = !isPreview() && keyguard.isKeyguardLocked();
        }

        @Override public void onVisibilityChanged(boolean nowVisible) {
            visible = nowVisible;
            if (!visible && !isPreview() && (!power.isInteractive() || keyguard.isKeyguardLocked())) {
                waitingForUnlock = true;
                animationStart = 0;
                unlockTime = 0;
            }
            schedule(0);
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            surfaceReady = true;
            drawn = -1f;
            if (visible) {
                schedule(0);
            } else {
                refreshPhotos();
                draw(isPreview() || waitingForUnlock ? 0f : 1f);
            }
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder holder) {
            surfaceReady = false;
            handler.removeCallbacks(frame);
            super.onSurfaceDestroyed(holder);
        }

        @Override public void onDestroy() {
            surfaceReady = false;
            handler.removeCallbacks(frame);
            if (receiverRegistered) {
                unregisterReceiver(events);
                receiverRegistered = false;
            }
            super.onDestroy();
        }

        @Override public void onTouchEvent(MotionEvent event) {
            if (isPreview() && event.getActionMasked() == MotionEvent.ACTION_UP) {
                previewPlayed = true;
                startAnimation(SystemClock.uptimeMillis());
                schedule(0);
            }
            super.onTouchEvent(event);
        }

        private void schedule(long delay) {
            handler.removeCallbacks(frame);
            if (visible && surfaceReady) {
                handler.postDelayed(frame, delay);
            }
        }

        private void startAnimation(long startTime) {
            animationDurationMs = RippleSettings.durationMs(RippleWallpaperService.this);
            effect = RippleSettings.effect(RippleWallpaperService.this);
            animationStart = startTime;
        }

        private void update() {
            refreshPhotos();
            long now = SystemClock.uptimeMillis();
            if (isPreview() && !previewPlayed) {
                previewPlayed = true;
                startAnimation(now + 430);
            }
            if (!isPreview() && (keyguard.isKeyguardLocked() || !power.isInteractive())) {
                waitingForUnlock = true;
                animationStart = 0;
                draw(0f);
                if (power.isInteractive()) {
                    schedule(100);
                }
                return;
            }
            if (!RippleSettings.isEnabled(RippleWallpaperService.this)) {
                waitingForUnlock = false;
                animationStart = 0;
                unlockTime = 0;
                draw(1f);
                return;
            }
            if (waitingForUnlock) {
                waitingForUnlock = false;
                if (unlockTime == 0 || now - unlockTime < 2500) {
                    startAnimation(now);
                }
                unlockTime = 0;
            }

            float progress = animationStart == 0 ? 1f : Math.max(0f,
                Math.min(1f, (now - animationStart) / (float) animationDurationMs));
            draw(progress);
            if (progress < 1f) {
                schedule(now < animationStart ? animationStart - now : 16);
            } else {
                animationStart = 0;
            }
        }

        private void refreshPhotos() {
            if (!imageChanged) {
                return;
            }
            imageChanged = false;
            try {
                Bitmap lock = WallpaperPhotos.read(RippleWallpaperService.this, WallpaperPhotos.LOCK);
                Bitmap home = WallpaperPhotos.read(RippleWallpaperService.this, WallpaperPhotos.HOME);
                renderer.setPhotos(lock, home);
                drawn = -1f;
            } catch (IOException | RuntimeException error) {
                Log.w("RippleWallpaper", "Could not load wallpaper photos", error);
            }
        }

        private void draw(float progress) {
            if (drawn == progress || !surfaceReady) {
                return;
            }
            SurfaceHolder holder = getSurfaceHolder();
            Canvas canvas;
            try {
                canvas = holder.lockHardwareCanvas();
            } catch (IllegalStateException | IllegalArgumentException error) {
                surfaceReady = false;
                return;
            }
            if (canvas != null) {
                try {
                    renderer.draw(canvas, progress, effect);
                    drawn = progress;
                } finally {
                    holder.unlockCanvasAndPost(canvas);
                }
            }
        }
    }
}
