package local.ripple.wallpaper;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;

public final class PreviewActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Bitmap lock;
        Bitmap home;
        try {
            lock = WallpaperPhotos.read(this, WallpaperPhotos.LOCK);
            home = WallpaperPhotos.read(this, WallpaperPhotos.HOME);
        } catch (IOException | RuntimeException exception) {
            Toast.makeText(this, "暂时无法打开预览，请重新选择图片。", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (lock == null || home == null) {
            finish();
            return;
        }

        getWindow().setDecorFitsSystemWindows(false);
        FrameLayout content = new FrameLayout(this);
        PreviewView preview = new PreviewView(this, lock, home);
        content.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        setContentView(content);
        content.post(() -> {
            WindowInsetsController insets = content.getWindowInsetsController();
            if (insets != null) {
                insets.hide(WindowInsets.Type.systemBars());
                insets.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        });
        TextView back = control("返回");
        TextView replay = control("重播");
        FrameLayout.LayoutParams backPosition = new FrameLayout.LayoutParams(-2, -2,
            Gravity.TOP | Gravity.START);
        backPosition.leftMargin = dp(18);
        backPosition.topMargin = dp(48);
        FrameLayout.LayoutParams replayPosition = new FrameLayout.LayoutParams(-2, -2,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        replayPosition.bottomMargin = dp(34);
        content.addView(back, backPosition);
        content.addView(replay, replayPosition);
        back.setOnClickListener(view -> finish());
        replay.setOnClickListener(view -> preview.play());
        preview.setOnClickListener(view -> preview.play());
        preview.play();
    }

    private TextView control(String label) {
        TextView control = new TextView(this);
        control.setText(label);
        control.setTextSize(15);
        control.setTextColor(Color.WHITE);
        control.setGravity(Gravity.CENTER);
        control.setMinHeight(dp(44));
        control.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(20));
        background.setColor(Color.argb(176, 13, 22, 29));
        control.setBackground(background);
        return control;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class PreviewView extends View {
        private final RippleRenderer renderer = new RippleRenderer();
        private long start;
        private int animationDurationMs;
        private RippleSettings.Effect effect;

        PreviewView(Context context, Bitmap lock, Bitmap home) {
            super(context);
            renderer.setPhotos(lock, home);
        }

        void play() {
            animationDurationMs = RippleSettings.durationMs(getContext());
            effect = RippleSettings.effect(getContext());
            start = SystemClock.uptimeMillis() + 400;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            long untilStart = start - SystemClock.uptimeMillis();
            float progress = Math.max(0f, Math.min(1f,
                -untilStart / (float) animationDurationMs));
            renderer.draw(canvas, progress, effect);
            if (untilStart >= 0) {
                postInvalidateDelayed(untilStart + 1);
            } else if (progress < 1f) {
                postInvalidateOnAnimation();
            }
        }
    }
}
