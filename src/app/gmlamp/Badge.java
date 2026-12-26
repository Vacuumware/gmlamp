package app.gmlamp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

/** The notification large icon: the widget's lamp in small. */
final class Badge {

    private Badge() {
    }

    /** Draws tile, ring (only with attention), lamp, and G, as the widget does. */
    static Bitmap draw(Context context, Lamp lamp) {
        int side = context.getResources().getDimensionPixelSize(
                android.R.dimen.notification_large_icon_width);
        Bitmap bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Drawable tile = context.getDrawable(R.drawable.tile);
        Drawable ring = lamp.attention ? context.getDrawable(R.drawable.ring) : null;
        Drawable light = context.getDrawable(LampWidget.lampDrawable(lamp.kind));
        Drawable g = context.getDrawable(R.drawable.g_layer);

        // The layers' insets are in dp and do not shrink with smaller bounds, so they are drawn
        // at the tile's own size and the canvas is scaled, as fitCenter does on the widget.
        int size = tile.getIntrinsicWidth();
        float scale = side / (float) size;
        canvas.scale(scale, scale);
        for (Drawable layer : new Drawable[] {tile, ring, light, g}) {
            if (layer != null) {
                layer.setBounds(0, 0, size, size);
                layer.draw(canvas);
            }
        }
        return bitmap;
    }
}
