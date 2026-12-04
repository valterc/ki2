package com.valterc.ki2.views.battery;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

public abstract class BaseRenderer implements IBatteryViewRenderer {

    protected final RectF rect = new RectF();

    protected final Paint paintBorder;
    protected final Paint paintBackground;
    protected final Paint paintForeground;

    protected final Path pathBorder;
    protected final Path pathValue;
    protected final Path pathBackground;

    public BaseRenderer() {
        paintBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        paintBorder.setStyle(Paint.Style.STROKE);
        paintBorder.setStrokeWidth(1);

        paintBackground = new Paint(Paint.FILTER_BITMAP_FLAG);
        paintBackground.setStyle(Paint.Style.FILL);

        paintForeground = new Paint(Paint.FILTER_BITMAP_FLAG);
        paintForeground.setStyle(Paint.Style.FILL);

        pathBorder = new Path();
        pathValue = new Path();
        pathBackground = new Path();
    }

    protected abstract void generatePaths(BatteryView batteryView, int internalWidth, int internalHeight);

    /**
     * Get the length of the battery tip for a battery with the given length.
     *
     * @param length Length of the battery, along the axis of the tip.
     * @return Length of the tip.
     */
    protected float getTipLength(int length) {
        return Math.max(length * .1f, 2);
    }

    /**
     * Get the horizontal tip length for paths that will be rotated 90 degrees and scaled by height / width to fill a
     * vertical battery. The tip length is computed on the final (vertical) battery length and the scale is undone, so
     * that the tip stays proportional to the vertical battery.
     *
     * @param internalWidth  Width of the vertical battery.
     * @param internalHeight Height of the vertical battery.
     * @return Length of the tip to use when generating the horizontal paths.
     */
    protected float getRotatedTipLength(int internalWidth, int internalHeight) {
        if (internalWidth <= 0 || internalHeight <= 0) {
            return getTipLength(internalWidth);
        }
        return getTipLength(internalHeight) * internalWidth / internalHeight;
    }

    @Override
    public void updateSettings(BatteryView batteryView) {
        paintBorder.setStrokeWidth(batteryView.getBorderStrokeWidth());
    }

    @Override
    public void render(BatteryView batteryView, Canvas canvas, int internalWidth, int internalHeight) {
        generatePaths(batteryView, internalWidth, internalHeight);

        paintBorder.setColor(batteryView.getBorderColor());
        paintBackground.setColor(batteryView.getBackgroundColor());
        paintForeground.setColor(batteryView.getForegroundColor());

        canvas.drawPath(pathBackground, paintBackground);
        canvas.drawPath(pathValue, paintForeground);

        paintBorder.setStyle(Paint.Style.STROKE);
        canvas.drawPath(pathBackground, paintBorder);

        paintBorder.setStyle(Paint.Style.FILL_AND_STROKE);
        canvas.drawPath(pathBorder, paintBorder);
    }

}
