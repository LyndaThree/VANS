package com.atakmap.android.vans.tflite.tracking;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Paint.Cap;
import android.graphics.Paint.Join;
import android.graphics.Paint.Style;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;

import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.tflite.env.BorderedText;
import com.atakmap.android.vans.tflite.env.ImageUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MultiBoxTracker {
    private static final float TEXT_SIZE_DIP = 18;
    private static final float MIN_RECT_SIZE = 16f;
    private static final int[] COLORS = {
            Color.BLUE,
            Color.RED,
            Color.GREEN,
            Color.YELLOW,
            Color.CYAN,
            Color.MAGENTA,
            Color.WHITE,
            Color.parseColor("#55FF55"),
            Color.parseColor("#FFA500"),
            Color.parseColor("#FF8888"),
            Color.parseColor("#AAAAFF"),
            Color.parseColor("#FFFFAA"),
            Color.parseColor("#55AAAA"),
            Color.parseColor("#AA33AA"),
            Color.parseColor("#0D0068")
    };

    private final List<TrackedRecognition> trackedObjects = new ArrayList<>();
    private final Paint boxPaint;
    private final BorderedText borderedText;
    private int frameWidth, frameHeight, sensorOrientation;

    public MultiBoxTracker(final Context context) {
        boxPaint = new Paint();
        boxPaint.setColor(Color.RED);
        boxPaint.setStyle(Style.STROKE);
        boxPaint.setStrokeWidth(10.0f);
        boxPaint.setStrokeCap(Cap.ROUND);
        boxPaint.setStrokeJoin(Join.ROUND);
        boxPaint.setStrokeMiter(100);

        borderedText = new BorderedText(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                        TEXT_SIZE_DIP,
                        context.getResources().getDisplayMetrics()));
    }

    public synchronized void setFrameConfig(int width, int height, int sensorOrientation) {
        frameWidth = width;
        frameHeight = height;
        this.sensorOrientation = sensorOrientation;
    }

    public synchronized void trackResults(final List<Detector.Recognition> results) {
        trackedObjects.clear();

        for (final Detector.Recognition result : results) {
            if (result.getLocation() == null
                    || result.getLocation().width() < MIN_RECT_SIZE
                    || result.getLocation().height() < MIN_RECT_SIZE) continue;

            float confidencePct = 100 * result.getConfidence();
            String label = !TextUtils.isEmpty(result.getTitle())
                    ? String.format(Locale.getDefault(), "%s %.2f%%", result.getTitle(), confidencePct)
                    : String.format(Locale.getDefault(), "%.2f%%", confidencePct);

            trackedObjects.add(
                    new TrackedRecognition(
                            new RectF(result.getLocation()),
                            COLORS[trackedObjects.size()],
                            label));

            if (trackedObjects.size() >= COLORS.length) break;
        }
    }

    public synchronized void draw(final Canvas canvas, final Matrix viewMatrix) {
        canvas.drawColor(Color.TRANSPARENT);

        Matrix frameToCanvas = ImageUtils.getTransformationMatrix(
                frameWidth, frameHeight,
                canvas.getWidth(), canvas.getHeight(),
                sensorOrientation, false);

        if (viewMatrix != null)
            frameToCanvas.postConcat(viewMatrix);

        final RectF bounds = new RectF(0, 0, frameWidth, frameHeight);
        frameToCanvas.mapRect(bounds);

        for (final TrackedRecognition recog : trackedObjects) {
            final RectF rect = new RectF(recog.rect);
            boxPaint.setColor(recog.color);

            frameToCanvas.mapRect(rect);

            float cornerRadius = Math.min(rect.width(), rect.height()) / 8f;
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, boxPaint);

            float posY = rect.top - bounds.top > TEXT_SIZE_DIP * 2 + 20
                    ? rect.top - 20
                    : rect.bottom + TEXT_SIZE_DIP * 2 + 10;
            borderedText.drawText(canvas, rect.left, posY, recog.label);
        }
    }

    private static class TrackedRecognition {
        RectF rect;
        int color;
        String label;

        public TrackedRecognition(RectF rect, int color, String label) {
            this.rect = rect;
            this.color = color;
            this.label = label;
        }
    }
}