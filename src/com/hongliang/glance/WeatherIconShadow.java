package com.hongliang.glance;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

/** Render on a bitmap so the launcher receives the same icon as the settings preview. */
final class WeatherIconShadow {
    private WeatherIconShadow() {}

    static Bitmap render(Context context, int drawableId, int step) {
        float density = context.getResources().getDisplayMetrics().density;
        int size = Math.round(31 * density);
        int iconSize = Math.round(23 * density);
        int before = Math.round(4 * density);
        Bitmap icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.setDensity(context.getResources().getDisplayMetrics().densityDpi);
        Drawable drawable = context.getDrawable(drawableId).mutate();
        drawable.setBounds(before, before, before + iconSize, before + iconSize);
        drawable.draw(new Canvas(icon));

        int color = TextShadow.color(step);
        if (color == 0) return icon;
        Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG);
        blur.setMaskFilter(new BlurMaskFilter(1.5f * density, BlurMaskFilter.Blur.NORMAL));
        int[] offset = new int[2];
        Bitmap mask = icon.extractAlpha(blur, offset);
        mask.setDensity(icon.getDensity());
        Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        result.setDensity(icon.getDensity());
        Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        tint.setColor(color);
        Canvas canvas = new Canvas(result);
        canvas.drawBitmap(mask, offset[0], offset[1] + Math.round(density), tint);
        canvas.drawBitmap(icon, 0, 0, null);
        mask.recycle();
        icon.recycle();
        return result;
    }
}
