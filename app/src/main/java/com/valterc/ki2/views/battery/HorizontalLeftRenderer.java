package com.valterc.ki2.views.battery;

import android.graphics.Path;

public class HorizontalLeftRenderer extends BaseRenderer {

    private static final float[] NON_FULL_CORNER_RADIUS = new float[]{0, 0, 2, 2, 2, 2, 0, 0};
    private static final float[] FULL_CORNER_RADIUS = new float[]{2, 2, 2, 2, 2, 2, 2, 2};

    public HorizontalLeftRenderer() {
    }

    protected void generatePaths(BatteryView batteryView, int internalWidth, int internalHeight) {
        generatePaths(batteryView, internalWidth, internalHeight, getTipLength(internalWidth));
    }

    /**
     * Generate the paths of a horizontal battery with the tip on the left.
     *
     * @param tipLength Horizontal length of the tip, allows renderers that transform the paths to keep the tip
     *                  proportional to the final battery shape.
     */
    void generatePaths(BatteryView batteryView, int internalWidth, int internalHeight, float tipLength) {
        pathBackground.reset();
        pathValue.reset();
        pathBorder.reset();

        rect.left = batteryView.getPaddingStart() + tipLength;
        rect.top = batteryView.getPaddingTop() + paintBorder.getStrokeWidth() / 2;
        rect.right = batteryView.getPaddingStart() + internalWidth - paintBorder.getStrokeWidth() / 2;
        rect.bottom = batteryView.getPaddingTop() + internalHeight - paintBorder.getStrokeWidth() / 2;

        pathBackground.addRoundRect(rect, 2, 2, Path.Direction.CW);

        rect.left = batteryView.getPaddingStart() + tipLength;
        rect.right = batteryView.getPaddingStart() + internalWidth - paintBorder.getStrokeWidth() / 2;
        rect.left = batteryView.getPaddingStart() + tipLength + (rect.right - rect.left) * (1 - batteryView.getValue());

        if (batteryView.getValue() > 0.99) {
            pathValue.addRoundRect(rect, FULL_CORNER_RADIUS, Path.Direction.CW);
        } else {
            pathValue.addRoundRect(rect, NON_FULL_CORNER_RADIUS, Path.Direction.CW);
        }

        rect.left = batteryView.getPaddingStart();
        rect.top = batteryView.getPaddingTop() + internalHeight * .3f;
        rect.right = batteryView.getPaddingStart() + tipLength;
        rect.bottom = batteryView.getPaddingTop() + internalHeight - internalHeight * .3f;

        pathBackground.addRect(rect, Path.Direction.CW);
        pathBorder.addRect(rect, Path.Direction.CW);
    }

}
