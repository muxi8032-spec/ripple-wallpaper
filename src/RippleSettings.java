package local.ripple.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;

final class RippleSettings {
    static final int MIN_DURATION_MS = 600;
    static final int MAX_DURATION_MS = 2600;
    static final int DEFAULT_DURATION_MS = 1460;
    private static final String TRANSITION_ENABLED = "transition_enabled";
    private static final String TRANSITION_DURATION = "transition_duration_ms";
    private static final String TRANSITION_EFFECT = "transition_effect";

    enum Effect {
        RIPPLE,
        CROSSFADE
    }

    static boolean isEnabled(Context context) {
        return preferences(context).getBoolean(TRANSITION_ENABLED, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(TRANSITION_ENABLED, enabled).apply();
    }

    static Effect effect(Context context) {
        String value = preferences(context).getString(TRANSITION_EFFECT, null);
        return Effect.CROSSFADE.name().equals(value) ? Effect.CROSSFADE : Effect.RIPPLE;
    }

    static void setEffect(Context context, Effect effect) {
        preferences(context).edit().putString(TRANSITION_EFFECT, effect.name()).apply();
    }

    static int durationMs(Context context) {
        return clampDuration(preferences(context).getInt(TRANSITION_DURATION, DEFAULT_DURATION_MS));
    }

    static void setDurationMs(Context context, int durationMs) {
        preferences(context).edit().putInt(TRANSITION_DURATION, clampDuration(durationMs)).apply();
    }

    private static int clampDuration(int durationMs) {
        return Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, durationMs));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("wallpaper_options", Context.MODE_PRIVATE);
    }
}
