package com.pixelfox.agenda.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import androidx.core.content.ContextCompat;
import com.pixelfox.agenda.R;

import android.util.LruCache;

public class AvatarHelper {

    private static final LruCache<String, Drawable> sAvatarCache = new LruCache<>(50);

    private static final int[] COLORS = {
            0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF9575CD,
            0xFF7986CB, 0xFF64B5F6, 0xFF4FC3F7, 0xFF4DD0E1,
            0xFF4DB6AC, 0xFF81C784, 0xFFAED581, 0xFFFFD54F,
            0xFFFFB74D, 0xFFFF8A65, 0xFFA1887F, 0xFF90A4AE
    };

    private static final int NEUTRAL_COLOR = 0xFF90A4AE; // Blue Grey 300

    public static Drawable getInitialAvatar(Context context, String name) {
        if (name == null || name.trim().isEmpty()) {
            return ContextCompat.getDrawable(context, R.drawable.ic_person);
        }

        String cacheKey = name.trim().toUpperCase();
        Drawable cached = sAvatarCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        String initial = cacheKey.substring(0, 1);
        
        int color;
        if (name.equalsIgnoreCase("Usuario") || name.equalsIgnoreCase("User") || name.length() > 20) {
            color = NEUTRAL_COLOR;
        } else {
            color = COLORS[Math.abs(name.hashCode()) % COLORS.length];
        }

        int size = 120; // Tamaño adecuado para avatares
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        // Fondo
        Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        backgroundPaint.setColor(color);
        canvas.drawRect(0, 0, size, size, backgroundPaint);

        // Texto
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(size * 0.5f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));

        Rect bounds = new Rect();
        textPaint.getTextBounds(initial, 0, 1, bounds);
        float y = (size / 2f) - bounds.centerY();

        canvas.drawText(initial, size / 2f, y, textPaint);

        Drawable result = new BitmapDrawable(context.getResources(), bitmap);
        sAvatarCache.put(cacheKey, result);
        return result;
    }
}
