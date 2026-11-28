package local.ripple.wallpaper;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

final class RippleRenderer {
    private static final String WAVE = """
        uniform shader lockPhoto;
        uniform shader homePhoto;
        uniform float2 origin;
        uniform float scale;
        uniform float front;
        uniform float progress;

        float bell(float x) {
            return exp(-x * x);
        }

        half4 main(float2 point) {
            float2 delta = point - origin;
            float distance = length(delta);
            float2 radial = delta / max(distance, 1.0);
            float2 tangent = float2(-radial.y, radial.x);
            float alive = smoothstep(0.035, 0.19, progress)
                * (1.0 - smoothstep(0.78, 0.985, progress));

            float angleWave = radial.x * radial.y * 1.8
                + 0.36 * radial.x * (3.0 * radial.y * radial.y - radial.x * radial.x);
            float shape = (16.0 * angleWave
                + 9.0 * radial.x * sin(progress * 5.0 - radial.y * 2.2)) * scale * alive;
            float gap = (distance - front - shape) / scale;

            float face = bell((gap + 1.0) / 21.0) - 0.75 * bell((gap + 32.0) / 24.0);
            float upperArc = smoothstep(0.10, 0.90, -radial.y);
            float wakeFade = 1.0 - smoothstep(
                mix(0.30, 0.47, upperArc), mix(0.50, 0.72, upperArc), progress);
            float wake = (bell((gap + 82.0) / 18.0) - 0.76 * bell((gap + 103.0) / 23.0))
                * wakeFade;
            float depth = (38.0 * face + 15.0 * wake) * alive * scale;
            float2 prism = radial * depth + tangent * (depth * 0.21 * angleWave);
            float reveal = 1.0 - smoothstep(-31.0, 24.0, gap);
            half4 outgoing = lockPhoto.eval(point + 0.8 * prism);
            half4 incoming = homePhoto.eval(point - prism);
            half4 color = mix(outgoing, incoming, half(reveal));

            float upperLight = clamp(dot(radial, float2(-0.60, -0.80)), 0.0, 1.0);
            float opposed = clamp(dot(radial, float2(0.81, 0.59)), 0.0, 1.0);
            float specular = bell((gap - 1.0) / 4.3)
                * (0.045 + 0.19 * upperLight * upperLight + 0.035 * opposed);
            float scattered = 0.065 * bell((gap + 7.0) / 13.5) * (0.28 + upperLight);
            float occlusion = 0.23 * bell((gap + 22.0) / 12.0) * (1.0 - 0.48 * upperLight);
            float echoLight = 0.085 * bell((gap + 77.0) / 7.5) * (0.17 + upperLight) * wakeFade;
            float echoDark = 0.12 * bell((gap + 92.0) / 10.0) * (1.0 - 0.61 * upperLight) * wakeFade;

            half3 sourceLight = max(outgoing.rgb, incoming.rgb);
            half3 reflection = mix(half3(0.64, 0.76, 0.83), sourceLight, half(0.42));
            color.rgb *= half(1.0 - alive * (occlusion + echoDark));
            color.rgb = mix(color.rgb, reflection * color.a,
                half(alive * (specular + scattered + echoLight)));
            return color;
        }
        """;

    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint wavePaint = new Paint();
    private final RectF bounds = new RectF();
    private Bitmap lock;
    private Bitmap home;
    private RuntimeShader wave;
    private int shaderWidth;
    private int shaderHeight;

    void setPhotos(Bitmap lock, Bitmap home) {
        this.lock = lock;
        this.home = home;
        wave = null;
        wavePaint.setShader(null);
    }

    void draw(Canvas canvas, float progress, RippleSettings.Effect effect) {
        int width = canvas.getWidth();
        int height = canvas.getHeight();
        if (lock == null || home == null || progress == 0f || progress == 1f) {
            Bitmap photo = progress < .5f ? lock : home;
            drawStill(canvas, photo != null ? photo : (home != null ? home : lock));
            return;
        }
        if (effect == RippleSettings.Effect.CROSSFADE) {
            drawStill(canvas, lock);
            float blend = progress * progress * (3f - 2f * progress);
            imagePaint.setAlpha(Math.round(255f * blend));
            drawStill(canvas, home);
            imagePaint.setAlpha(255);
            return;
        }
        if (!canvas.isHardwareAccelerated()) {
            drawStill(canvas, progress < .5f ? lock : home);
            return;
        }
        if (wave == null || shaderWidth != width || shaderHeight != height) {
            wave = new RuntimeShader(WAVE);
            BitmapShader lockLayer = fit(lock, width, height);
            BitmapShader homeLayer = fit(home, width, height);
            wave.setInputShader("lockPhoto", lockLayer);
            wave.setInputShader("homePhoto", homeLayer);
            wavePaint.setShader(wave);
            shaderWidth = width;
            shaderHeight = height;
        }

        float scale = Math.min(width, height) / 1080f;
        float x = width * .5f;
        float y = height * .72f;
        float farCorner = (float) Math.hypot(x, Math.max(y, height - y));
        float eased = .25f * progress + .375f * (1f - (float) Math.cos(Math.PI * progress));
        float front = eased * (farCorner + 150f * scale) - 48f * scale;
        wave.setFloatUniform("origin", x, y);
        wave.setFloatUniform("scale", scale);
        wave.setFloatUniform("front", front);
        wave.setFloatUniform("progress", progress);
        canvas.drawRect(0, 0, width, height, wavePaint);
    }

    private void drawStill(Canvas canvas, Bitmap photo) {
        if (photo == null) {
            canvas.drawColor(Color.rgb(17, 39, 50));
            return;
        }
        fitBounds(photo, canvas.getWidth(), canvas.getHeight());
        canvas.drawBitmap(photo, null, bounds, imagePaint);
    }

    private BitmapShader fit(Bitmap photo, int width, int height) {
        float scale = fitBounds(photo, width, height);
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(bounds.left, bounds.top);
        BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        shader.setLocalMatrix(matrix);
        return shader;
    }

    private float fitBounds(Bitmap photo, int width, int height) {
        float scale = Math.max(width / (float) photo.getWidth(),
            height / (float) photo.getHeight());
        float fittedWidth = photo.getWidth() * scale;
        float fittedHeight = photo.getHeight() * scale;
        float left = (width - fittedWidth) * .5f;
        float top = (height - fittedHeight) * .5f;
        bounds.set(left, top, left + fittedWidth, top + fittedHeight);
        return scale;
    }
}
