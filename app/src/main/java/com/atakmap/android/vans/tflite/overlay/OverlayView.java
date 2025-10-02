package com.atakmap.android.vans.tflite.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.util.AttributeSet;
import android.view.View;

import java.util.LinkedList;
import java.util.List;

/** A simple View providing a render callback to other classes. */
public class OverlayView extends View {

    private Matrix viewMatrix = null;

    private final List<DrawCallback> callbacks = new LinkedList<>();

    public OverlayView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
    }

    public void setViewMatrix(Matrix matrix) {
        this.viewMatrix = matrix;
        postInvalidate();
    }

    public void addCallback(final DrawCallback callback) {
        callbacks.add(callback);
    }

    public void clearCallbacks() {
        callbacks.clear();
    }

    @Override
    public synchronized void draw(final Canvas canvas) {
        super.draw(canvas);
        for (final DrawCallback callback : callbacks)
            callback.drawCallback(canvas, viewMatrix);
    }

    /** Interface defining the callback for client classes. */
    public interface DrawCallback {
        void drawCallback(final Canvas canvas, Matrix viewMatrix);
    }
}
