package local.ripple.wallpaper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class WallpaperPhotos {
    private static final int FULL_SIZE = 2560;
    static final String LOCK = "lock-wallpaper.jpg";
    static final String HOME = "home-wallpaper.jpg";
    static final String CHANGED = "local.ripple.wallpaper.PHOTOS_CHANGED";

    static boolean has(Context context, String name) {
        return context.getFileStreamPath(name).isFile();
    }

    static Bitmap read(Context context, String name) throws IOException {
        return read(context, name, FULL_SIZE);
    }

    static Bitmap thumbnail(Context context, String name) throws IOException {
        return read(context, name, 512);
    }

    private static Bitmap read(Context context, String name, int maxSize) throws IOException {
        File file = context.getFileStreamPath(name);
        return file.isFile() ? decode(ImageDecoder.createSource(file), maxSize) : null;
    }

    static void save(Context context, String name, Uri uri) throws IOException {
        Bitmap photo = decode(ImageDecoder.createSource(context.getContentResolver(), uri), FULL_SIZE);
        AtomicFile file = new AtomicFile(context.getFileStreamPath(name));
        FileOutputStream output = file.startWrite();
        try {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                throw new IOException("Image could not be saved");
            }
            file.finishWrite(output);
        } catch (IOException | RuntimeException error) {
            file.failWrite(output);
            throw error;
        }
    }

    private static Bitmap decode(ImageDecoder.Source source, int maxSize) throws IOException {
        return ImageDecoder.decodeBitmap(source, (decoder, info, ignored) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            float scale = maxSize / (float) Math.max(width, height);
            if (scale < 1f) {
                decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                    Math.max(1, Math.round(height * scale)));
            }
        });
    }
}
