package local.ripple.wallpaper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.Locale;
import java.util.function.Consumer;

public final class WallpaperActivity extends Activity {
    private static final int SELECT_LOCK = 101;
    private static final int SELECT_HOME = 102;
    private static final int PAGE = 0xfff4f6fa;
    private static final int SURFACE = Color.WHITE;
    private static final int INK = 0xff202638;
    private static final int MUTED = 0xff5e687a;
    private static final int ACCENT = 0xff3c50d9;
    private static final int ACCENT_TEXT = 0xff3446c2;
    private static final int ACCENT_SURFACE = 0xffe9edff;
    private static final int CONTROL_SURFACE = 0xffedf0f6;

    private PhotoTile lockTile;
    private PhotoTile homeTile;
    private Button previewButton;
    private Button applyButton;
    private TextView restoreButton;
    private boolean saving;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(PAGE);
        getWindow().setNavigationBarColor(SURFACE);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout root = stack();
        root.setBackgroundColor(PAGE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout content = stack();
        content.setPadding(dp(20), dp(24), dp(20), dp(14));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        TextView heading = text("水波壁纸", 32, INK);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add(content, heading, 0);
        add(content, transitionCard(), 22);
        add(content, sectionTitle("壁纸照片"), 24);
        add(content, photoTiles(), 10);

        restoreButton = text("恢复静态壁纸", 14, MUTED);
        restoreButton.setGravity(Gravity.CENTER);
        restoreButton.setMinHeight(dp(48));
        restoreButton.setBackground(touchBackground(PAGE, 14));
        restoreButton.setOnClickListener(view -> restoreStaticWallpapers());
        restoreButton.setFocusable(true);
        add(content, restoreButton, 6);
        root.addView(actionBar(), new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        refreshPhoto(lockTile, WallpaperPhotos.LOCK);
        refreshPhoto(homeTile, WallpaperPhotos.HOME);
        updateControls();
    }

    private LinearLayout transitionCard() {
        LinearLayout card = stack();
        card.setBackground(rounded(SURFACE, 22));
        card.setPadding(dp(16), dp(10), dp(16), dp(4));
        Switch transition = new Switch(this);
        transition.setText("解锁转场");
        transition.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        transition.setTextSize(17);
        transition.setTextColor(INK);
        transition.setMinHeight(dp(50));
        transition.setChecked(RippleSettings.isEnabled(this));
        transition.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        transition.setTrackTintList(new ColorStateList(
            new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
            new int[] {ACCENT, 0xffa8b0bf}));
        transition.setOnCheckedChangeListener((button, enabled) ->
            RippleSettings.setEnabled(this, enabled));
        add(card, transition, 0);
        add(card, effectControl(), 4);
        addSpeedControl(card);
        return card;
    }

    private RadioGroup effectControl() {
        EffectSelector group = new EffectSelector();
        group.setOrientation(LinearLayout.HORIZONTAL);
        group.setPadding(dp(4), dp(4), dp(4), dp(4));
        group.setBackground(rounded(CONTROL_SURFACE, 15));
        RadioButton ripple = effectOption("水波");
        RadioButton crossfade = effectOption("交叉淡化");
        group.addView(ripple, new RadioGroup.LayoutParams(0, -2, 1f));
        group.addView(crossfade, new RadioGroup.LayoutParams(0, -2, 1f));

        RippleSettings.Effect selected = RippleSettings.effect(this);
        group.check(selected == RippleSettings.Effect.CROSSFADE ? crossfade.getId() : ripple.getId());
        styleEffectOption(ripple);
        styleEffectOption(crossfade);
        group.setOnCheckedChangeListener((parent, checked) -> {
            RippleSettings.setEffect(this, checked == crossfade.getId()
                ? RippleSettings.Effect.CROSSFADE : RippleSettings.Effect.RIPPLE);
            styleEffectOption(ripple);
            styleEffectOption(crossfade);
            group.animateSelection();
        });
        return group;
    }

    private final class EffectSelector extends RadioGroup {
        private final GradientDrawable thumb = rounded(SURFACE, 12);
        private float thumbLeft = Float.NaN;
        private ValueAnimator slide;

        EffectSelector() {
            super(WallpaperActivity.this);
        }

        void animateSelection() {
            View option = findViewById(getCheckedRadioButtonId());
            if (option == null || option.getWidth() == 0 || Float.isNaN(thumbLeft)) {
                invalidate();
                return;
            }
            if (slide != null) {
                slide.cancel();
            }
            slide = ValueAnimator.ofFloat(thumbLeft, option.getLeft());
            slide.setDuration(245);
            slide.setInterpolator(new PathInterpolator(.22f, .72f, .26f, 1f));
            slide.addUpdateListener(value -> {
                thumbLeft = (float) value.getAnimatedValue();
                invalidate();
            });
            slide.start();
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            View option = findViewById(getCheckedRadioButtonId());
            if (option != null) {
                if (slide == null || !slide.isRunning()) {
                    thumbLeft = option.getLeft();
                }
                int left = Math.round(thumbLeft);
                thumb.setBounds(left, option.getTop(), left + option.getWidth(), option.getBottom());
                thumb.draw(canvas);
            }
            super.dispatchDraw(canvas);
        }

        @Override protected void onDetachedFromWindow() {
            if (slide != null) {
                slide.cancel();
            }
            super.onDetachedFromWindow();
        }
    }

    private RadioButton effectOption(String title) {
        RadioButton option = new RadioButton(this);
        option.setId(View.generateViewId());
        option.setText(title);
        option.setTextSize(15);
        option.setButtonDrawable((Drawable) null);
        option.setGravity(Gravity.CENTER);
        option.setPadding(dp(6), 0, dp(6), 0);
        option.setMinHeight(dp(44));
        option.setBackgroundColor(Color.TRANSPARENT);
        return option;
    }

    private void styleEffectOption(RadioButton option) {
        boolean selected = option.isChecked();
        option.setTextColor(selected ? ACCENT_TEXT : MUTED);
        option.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void addSpeedControl(LinearLayout card) {
        final int stepMs = 20;
        int maxDuration = RippleSettings.MAX_DURATION_MS;
        int maxProgress = (maxDuration - RippleSettings.MIN_DURATION_MS) / stepMs;
        int defaultDuration = RippleSettings.DEFAULT_DURATION_MS;
        int defaultProgress = (maxDuration - defaultDuration) / stepMs;
        int selected = RippleSettings.durationMs(this);
        LinearLayout label = new LinearLayout(this);
        label.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text("速度", 15, INK);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView duration = text(durationText(selected), 14, ACCENT_TEXT);
        duration.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        duration.setPadding(dp(10), dp(4), dp(10), dp(4));
        duration.setBackground(rounded(ACCENT_SURFACE, 9));
        label.addView(duration, new LinearLayout.LayoutParams(-2, -2));
        add(card, label, 16);

        Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
        marker.setColor(ACCENT);
        marker.setStrokeWidth(dp(1));
        marker.setStrokeCap(Paint.Cap.ROUND);
        SeekBar speed = new SeekBar(this) {
            @Override protected synchronized void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float x = sliderPosition(this, defaultProgress);
                float y = getHeight() / 2f + dp(13);
                canvas.drawLine(x, y, x, y + dp(5), marker);
            }
        };
        speed.setMinHeight(dp(44));
        speed.setMax(maxProgress);
        speed.setProgress((maxDuration - selected) / stepMs);
        speed.setProgressTintList(ColorStateList.valueOf(ACCENT));
        speed.setProgressBackgroundTintList(ColorStateList.valueOf(0xffdce2ef));
        speed.setThumbTintList(ColorStateList.valueOf(ACCENT));
        speed.setContentDescription("过渡速度");
        speed.setStateDescription(duration.getText());
        add(card, speed, 2);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int durationMs = maxDuration - progress * stepMs;
                String value = durationText(durationMs);
                duration.setText(value);
                bar.setStateDescription(value);
                if (fromUser) {
                    RippleSettings.setDurationMs(WallpaperActivity.this, durationMs);
                }
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        FrameLayout scale = new FrameLayout(this);
        scale.setMinimumHeight(dp(44));
        scale.setPadding(dp(6), 0, dp(6), 0);
        TextView slower = text("慢", 12, MUTED);
        TextView faster = text("快", 12, MUTED);
        TextView reset = text("默认 · " + durationText(defaultDuration), 13, ACCENT_TEXT);
        reset.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        reset.setMinHeight(dp(44));
        reset.setPadding(dp(9), 0, dp(9), 0);
        reset.setOnClickListener(view -> {
            RippleSettings.setDurationMs(this, defaultDuration);
            speed.setProgress(defaultProgress);
        });
        reset.setFocusable(true);
        scale.addView(slower, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP));
        scale.addView(faster, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP));
        scale.addView(reset, new FrameLayout.LayoutParams(-2, -2,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scale.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop,
            oldRight, oldBottom) -> reset.setTranslationX(
                sliderPosition(speed, defaultProgress) - scale.getWidth() / 2f));
        add(card, scale, 0);
    }

    private float sliderPosition(SeekBar slider, int progress) {
        float fraction = progress / (float) slider.getMax();
        if (slider.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            fraction = 1f - fraction;
        }
        return slider.getPaddingLeft() + fraction
            * (slider.getWidth() - slider.getPaddingLeft() - slider.getPaddingRight());
    }

    private String durationText(int durationMs) {
        return String.format(Locale.CHINA, "%.2f 秒", durationMs / 1000f);
    }

    private LinearLayout photoTiles() {
        LinearLayout row = new LinearLayout(this);
        lockTile = photoTile("锁屏", SELECT_LOCK);
        homeTile = photoTile("桌面", SELECT_HOME);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1f);
        left.setMarginEnd(dp(10));
        row.addView(lockTile.card, left);
        row.addView(homeTile.card, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private PhotoTile photoTile(String role, int request) {
        LinearLayout card = stack();
        card.setPadding(dp(6), dp(6), dp(6), 0);
        card.setBackground(touchBackground(SURFACE, 18));
        card.setFocusable(true);
        card.setOnClickListener(view -> pick(request));

        FrameLayout picture = new FrameLayout(this);
        picture.setBackground(rounded(CONTROL_SURFACE, 13));
        picture.setClipToOutline(true);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.addView(image, new FrameLayout.LayoutParams(-1, -1));
        TextView placeholder = text("选择图片", 14, ACCENT_TEXT);
        placeholder.setGravity(Gravity.CENTER);
        picture.addView(placeholder, new FrameLayout.LayoutParams(-1, -1));
        card.addView(picture, new LinearLayout.LayoutParams(-1, dp(132)));

        LinearLayout caption = new LinearLayout(this);
        caption.setGravity(Gravity.CENTER_VERTICAL);
        caption.setPadding(dp(7), 0, dp(7), 0);
        caption.setMinimumHeight(dp(40));
        TextView name = text(role, 15, INK);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        caption.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView change = text("更换", 13, ACCENT_TEXT);
        caption.addView(change, new LinearLayout.LayoutParams(-2, -2));
        add(card, caption, 0);
        return new PhotoTile(card, image, placeholder, change, role);
    }

    private void refreshPhoto(PhotoTile tile, String file) {
        Bitmap thumbnail = null;
        try {
            thumbnail = WallpaperPhotos.thumbnail(this, file);
        } catch (IOException | RuntimeException error) {
            Log.w("RippleWallpaper", "Could not load the photo thumbnail", error);
        }
        tile.image.setImageBitmap(thumbnail);
        tile.placeholder.setVisibility(thumbnail == null ? View.VISIBLE : View.GONE);
        tile.change.setVisibility(thumbnail == null ? View.GONE : View.VISIBLE);
        tile.card.setContentDescription((thumbnail == null ? "选择" : "更换") + tile.role + "图片");
    }

    private LinearLayout actionBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(SURFACE);
        bar.setPadding(dp(20), dp(12), dp(20), dp(12));
        previewButton = button("预览", false);
        applyButton = button("应用壁纸", true);
        LinearLayout.LayoutParams previewSize = new LinearLayout.LayoutParams(0, -2, 1f);
        previewSize.setMarginEnd(dp(10));
        bar.addView(previewButton, previewSize);
        bar.addView(applyButton, new LinearLayout.LayoutParams(0, -2, 1.42f));
        previewButton.setOnClickListener(view -> startActivity(new Intent(this, PreviewActivity.class)));
        applyButton.setOnClickListener(view -> openSystemWallpaperPicker());
        return bar;
    }

    private void pick(int request) {
        Intent selection = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        selection.addCategory(Intent.CATEGORY_OPENABLE);
        selection.setType("image/*");
        try {
            startActivityForResult(selection, request);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "系统没有可用的图片选择器。", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != SELECT_LOCK && request != SELECT_HOME) ||
            result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri photo = data.getData();
        String destination = request == SELECT_LOCK ? WallpaperPhotos.LOCK : WallpaperPhotos.HOME;
        PhotoTile tile = request == SELECT_LOCK ? lockTile : homeTile;
        runPhotoOperation("Import wallpaper photo", () -> {
            WallpaperPhotos.save(getApplicationContext(), destination, photo);
            sendBroadcast(new Intent(WallpaperPhotos.CHANGED).setPackage(getPackageName()));
        }, success -> {
            if (success) {
                refreshPhoto(tile, destination);
            } else {
                Toast.makeText(this, "读取图片失败，请重新选择。", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openSystemWallpaperPicker() {
        Intent picker = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        picker.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            new ComponentName(this, RippleWallpaperService.class));
        try {
            startActivity(picker);
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, "系统没有打开动态壁纸设置。", Toast.LENGTH_LONG).show();
        }
    }

    private void restoreStaticWallpapers() {
        runPhotoOperation("Restore static wallpapers", () -> {
            Bitmap lock = WallpaperPhotos.read(this, WallpaperPhotos.LOCK);
            Bitmap home = WallpaperPhotos.read(this, WallpaperPhotos.HOME);
            if (lock == null || home == null) {
                throw new IOException("Both wallpaper photos are required");
            }
            WallpaperManager manager = WallpaperManager.getInstance(this);
            manager.setBitmap(lock, null, false, WallpaperManager.FLAG_LOCK);
            manager.setBitmap(home, null, false, WallpaperManager.FLAG_SYSTEM);
        }, success -> Toast.makeText(this,
            success ? "已恢复静态壁纸" : "恢复失败，请在系统设置中重新选择壁纸。",
            success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show());
    }

    private void runPhotoOperation(String name, PhotoOperation work, Consumer<Boolean> done) {
        saving = true;
        updateControls();
        new Thread(() -> {
            boolean success = false;
            try {
                work.run();
                success = true;
            } catch (IOException | RuntimeException error) {
                Log.w("RippleWallpaper", name, error);
            }
            boolean completed = success;
            runOnUiThread(() -> {
                if (isDestroyed()) {
                    return;
                }
                saving = false;
                done.accept(completed);
                updateControls();
            });
        }, name).start();
    }

    private interface PhotoOperation {
        void run() throws IOException;
    }

    private void updateControls() {
        boolean bothReady = WallpaperPhotos.has(this, WallpaperPhotos.LOCK)
            && WallpaperPhotos.has(this, WallpaperPhotos.HOME);
        boolean ready = bothReady && !saving;
        lockTile.card.setEnabled(!saving);
        homeTile.card.setEnabled(!saving);
        previewButton.setEnabled(ready);
        previewButton.setAlpha(ready ? 1f : .50f);
        applyButton.setEnabled(ready);
        applyButton.setAlpha(ready ? 1f : .50f);
        restoreButton.setVisibility(bothReady ? View.VISIBLE : View.GONE);
        restoreButton.setEnabled(ready);
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(50));
        button.setMinimumHeight(dp(50));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setStateListAnimator(null);
        button.setBackground(touchBackground(primary ? ACCENT : ACCENT_SURFACE, 16));
        button.setTextColor(primary ? Color.WHITE : ACCENT_TEXT);
        return button;
    }

    private TextView sectionTitle(String label) {
        TextView title = text(label, 17, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return title;
    }

    private TextView text(String value, int size, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    private LinearLayout stack() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(color);
        result.setCornerRadius(dp(radiusDp));
        return result;
    }

    private RippleDrawable touchBackground(int color, int radiusDp) {
        int tint = color == ACCENT ? 0x38ffffff : 0x1d3c50d9;
        return new RippleDrawable(ColorStateList.valueOf(tint), rounded(color, radiusDp),
            rounded(Color.WHITE, radiusDp));
    }

    private void add(LinearLayout group, View child, int marginTop) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(marginTop);
        group.addView(child, layout);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class PhotoTile {
        final LinearLayout card;
        final ImageView image;
        final TextView placeholder;
        final TextView change;
        final String role;

        PhotoTile(LinearLayout card, ImageView image, TextView placeholder, TextView change, String role) {
            this.card = card;
            this.image = image;
            this.placeholder = placeholder;
            this.change = change;
            this.role = role;
        }
    }
}
