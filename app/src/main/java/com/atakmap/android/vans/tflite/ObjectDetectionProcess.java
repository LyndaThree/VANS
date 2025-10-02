package com.atakmap.android.vans.tflite;

import static com.atakmap.android.vans.tflite.ObjectDetectionProcess.State.RESTARTING;
import static com.atakmap.android.vans.tflite.ObjectDetectionProcess.State.RUNNING;
import static com.atakmap.android.vans.tflite.ObjectDetectionProcess.State.STOPPED;
import static com.atakmap.android.vans.tflite.ObjectDetectionProcess.State.STOPPING;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.os.SystemClock;
import android.widget.Toast;

import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.tflite.env.ImageUtils;
import com.atakmap.android.vans.tflite.overlay.OverlayView;
import com.atakmap.android.vans.tflite.tracking.DetectionList;
import com.atakmap.android.vans.tflite.tracking.MultiBoxTracker;
import com.atakmap.android.vans.util.BitmapProvider;
import com.atakmap.android.vans.util.MathUtil;
import com.atakmap.android.vans.util.Toaster;
import com.atakmap.coremap.filesystem.FileSystemUtils;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.math.PointD;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ObjectDetectionProcess implements Prefs.PrefChangedListener {
    private static final String TAG = VANSPlugin.PREFIX + "ObjectDetectionProcess";

    public static final int SCREEN_ORIENTATION = 90;
    private static final boolean SAVE_PREVIEW_BITMAP = false; // for debugging

    private final Context pluginCtx;
    private final SharedPreferences prefs;
    private final OverlayView overlayView;
    private final BitmapProvider bitmapProvider;
    private final KLVItem klvItem;
    private final DetectionList detectionList;

    private long interval;
    private int frameWidth = 0, frameHeight = 0, modelInputSize = 0;
    private Detector detector;
    private Bitmap modelInputBitmap = null;

    private Matrix frameToModelMatrix, modelToFrameMatrix;

    private final MultiBoxTracker boxTracker;
    private Future<?> schedulerHandle = null;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private boolean processing = false;

    enum State { STOPPED, RUNNING, STOPPING, RESTARTING }
    private State state = STOPPED;
    private State getState() {
        return state;
    }
    private Set<String> filterClasses;

    private int
            maxErrorStreak = Prefs.getInt(Prefs.OBJECT_DETECTION_MAX_ERROR_STREAK),
            errorStreak = 0;

    public ObjectDetectionProcess(Context pluginCtx, OverlayView overlayView, long interval, BitmapProvider bitmapProvider, KLVItem klvItem) {
        this.pluginCtx = pluginCtx;
        this.overlayView = overlayView;
        this.interval = interval;
        this.bitmapProvider = bitmapProvider;
        this.klvItem = klvItem;

        this.boxTracker = new MultiBoxTracker(pluginCtx);
        this.detectionList = new DetectionList();

        updateDimensions();
        prefs = Prefs.getSharedPrefs();
        Prefs.addPrefChangedListener(this,
                Prefs.OBJECT_DETECTION_MODEL_FILENAME,
                Prefs.OBJECT_DETECTION_MAX_ERROR_STREAK,
                Prefs.PREF_OBJECTDETECTION_CLASS_FILTER + Prefs.getModelFilename());
    }

    public boolean isReady() {
        return frameHeight > 0 && frameWidth > 0 && detector != null;
    }

    public boolean isRunning() {
        return state == RUNNING;
    }

    public boolean isStopping() {
        return state == STOPPING;
    }

    public void dispose() {
        stop();
        Prefs.removePrefChangedListener(this);
    }

    public void updateInterval(long interval) {
        this.interval = interval;
    }

    private boolean updateModel() {
        detector = null;
        String modelFilename = Prefs.getModelFilename();

        if (!TFLiteUtil.assetOrFileExists(pluginCtx.getAssets(), modelFilename)) {
            modelFilename = Prefs.Defaults.getString(Prefs.OBJECT_DETECTION_MODEL_FILENAME);
            Prefs.edit().putString(Prefs.OBJECT_DETECTION_MODEL_FILENAME, modelFilename).apply();
            Toaster.show("Model reset to default");
        }

        filterClasses = new HashSet<>(prefs.getStringSet(
                Prefs.PREF_OBJECTDETECTION_CLASS_FILTER+modelFilename,
                new HashSet<>()));

        try {
            detector = TFLiteUtil.getDetector(modelFilename,pluginCtx);
            modelInputSize = detector.getModelInputSize();
            return true;

        } catch (IOException e) {
            Log.e(TAG, "Failed to initialize Detector", e);
            Toaster.show("Detector could not be initialized. Bad model file or path: " + modelFilename);
        } catch (TFLiteException e) {
            Log.e(TAG, "Failed to initialize Detector", e);
            Toaster.show("Detector could not be initialized. Invalid model file: " + modelFilename);
        } catch (Throwable e) {
            Log.e(TAG, "Failed to initialize Detector", e);
            Toaster.show("Detector could not be initialized. " + e.getLocalizedMessage()+ " " + modelFilename);
        }
        return false;
    }

    private void updateDimensions() {
        updateDimensions(overlayView.getWidth(), overlayView.getHeight(), SCREEN_ORIENTATION);
    }

    private void updateDimensions(int width, int height, final int rotation) {
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot initialize detector with width or height of 0. Will try again on detector start.");
            return;
        }

        int sensorOrientation = rotation - SCREEN_ORIENTATION;

        frameWidth = width;
        frameHeight = height;

        boxTracker.setFrameConfig(frameWidth, frameHeight, sensorOrientation);

        modelInputBitmap = Bitmap.createBitmap(modelInputSize, modelInputSize, Bitmap.Config.ARGB_8888);

        frameToModelMatrix = ImageUtils.getTransformationMatrix(
                frameWidth, frameHeight,
                modelInputSize, modelInputSize,
                sensorOrientation, false);

        modelToFrameMatrix = new Matrix();
        frameToModelMatrix.invert(modelToFrameMatrix);
    }

    private Bitmap getBitmap() {
        Bitmap b = bitmapProvider.getBitmap();
        if (b == null && state != STOPPING) {
            if (!bitmapProvider.startup())
                return null;
            b = bitmapProvider.getBitmap();
        }
        return b;
    }

    private void process() {
        if (processing) {
//            Log.i(TAG, "Already processing, skipping...");
            return;
        }

        if (state == STOPPING || state == RESTARTING) {
            draw(null);
            schedulerHandle.cancel(false);
            schedulerHandle = null;
            if (state == RESTARTING) {
                start();
            } else {
                state = STOPPED;
            }
            return;
        }

        Bitmap frameBitmap = getBitmap();
        if (frameBitmap == null || frameBitmap.isRecycled()) {
            Log.w(TAG, "Bitmap is null or recycled, skipping...");
            draw(null);
            return;
        }

        processing = true;

        if (frameHeight != frameBitmap.getHeight() || frameWidth != frameBitmap.getWidth()) {
            updateDimensions(frameBitmap.getWidth(), frameBitmap.getHeight(), SCREEN_ORIENTATION);
        }

        try {
            final Canvas canvas = new Canvas(modelInputBitmap);
            canvas.drawBitmap(frameBitmap, frameToModelMatrix, null);
            // For examining the actual TF input.
            if (SAVE_PREVIEW_BITMAP) {
                ImageUtils.saveBitmap(modelInputBitmap);
            }

            runInBackground(
                    new Runnable() {
                        @Override
                        public void run() {
                            try {
                                final long startMillis = SystemClock.uptimeMillis();

                                final List<Detector.Recognition> results = detector
                                        .recognizeImage(modelInputBitmap);

                                if (results != null) {
                                    // Log.i(TAG, results.size() + " objects detected (" +
                                    //         (SystemClock.uptimeMillis() - startMillis) + "ms)");

                                    final List<Detector.Recognition> mappedRecognitions = new ArrayList<>();

                                    for (final Detector.Recognition result : results) {
                                        final RectF location = result.getLocation();

                                        if (location != null && result.getConfidence() >= detector.getObjThresh() && filterClass(result)) {

                                            modelToFrameMatrix.mapRect(location);

                                            result.setLocation(location);
                                            mappedRecognitions.add(result);

                                            if (klvItem != null) {
                                                PointD pointD = new PointD(location.centerX(), location.centerY());
                                                GeoPoint gp = MathUtil.boxPointToGeoPoint(pointD,
                                                        MathUtil.BoxD.fromBitmap(frameBitmap),
                                                        klvItem, true);
                                                detectionList.add(gp, result, frameBitmap, klvItem);
                                            }
                                        }
                                    }

                                    draw(mappedRecognitions);

                                    errorStreak = 0;
                                } else {
                                    Log.w(TAG, "Detection result is null, skipping...");
                                    errorStreak += 1;
                                }
                            } catch (NullPointerException e) {
                                Log.e(TAG, "Detector (probably) is null, skipping...", e);
                                errorStreak += 1;
                            } catch (Throwable e) {
                                Log.e(TAG, "Exception running detection, skipping...", e);
                                errorStreak += 1;
                            }

                            frameBitmap.recycle();

                            if (maxErrorStreak > 0 && errorStreak >= maxErrorStreak) {
                                String msg = errorStreak + " errors in a row, stopping detection...";
                                Toaster.show(msg, Toast.LENGTH_LONG);
                                Log.e(TAG, msg);
                                Prefs.setEnabled(false);
                            }

                            processing = false;
                        }
                    });
        } catch (Exception e) {
            Log.e(TAG, "Exception in calculate, skipping...", e);
            draw(null);
            processing = false;
        }
    }

    private void draw(List<Detector.Recognition> recognitions) {
        boxTracker.trackResults(
                recognitions == null ? new ArrayList<>() : recognitions);
        overlayView.postInvalidate();
    }

    public void start() {
        errorStreak = 0;

        if (state == RUNNING) {
            restart();
            return;
        }

        if (!updateModel()) {
            Prefs.setEnabled(false);
            stop();
            return;
        }

        try {
            schedulerHandle = scheduler.scheduleAtFixedRate(
                    new Runnable() {
                        @Override
                        public void run() {
                            if (!isReady())
                                updateDimensions();
                            if (!isReady()) {
                                Log.w(TAG, "Detector is not ready");
                                return;
                            }
                            process();
                        }
                    }, 500, interval, TimeUnit.MILLISECONDS);

            bitmapProvider.startup();

            overlayView.addCallback(new OverlayView.DrawCallback() {
                @Override
                public void drawCallback(final Canvas canvas, Matrix viewMatrix) {
                    boxTracker.draw(canvas, viewMatrix);
                }
            });

            state = RUNNING;

        } catch (Exception e) {
            Log.e(TAG, "Error starting detection: ", e);
            overlayView.clearCallbacks();
            bitmapProvider.shutdown();
            state = STOPPED;
        }
    }

    public void stop() {
        overlayView.clearCallbacks();
        bitmapProvider.shutdown();
        if (state == STOPPED) return;
        state = STOPPING;
        Log.d(TAG, "stopping...");
    }

    private void restart() {
        stop();
        state = RESTARTING;
        Log.d(TAG, "restarting...");
    }

    public void restartIfRunning() {
        if (state != RUNNING) return;
        restart();
    }

    protected synchronized void runInBackground(final Runnable r) {
        new Thread(r, TAG).start();
    }

    @Override
    public void onPrefChanged(String prefKey, Object newVal) {
        if (Prefs.OBJECT_DETECTION_MODEL_FILENAME.equals(prefKey)) {
            restartIfRunning();
        }
        if (Prefs.OBJECT_DETECTION_MAX_ERROR_STREAK.equals(prefKey)) {
            maxErrorStreak = (int) newVal;
        }
        if ((Prefs.PREF_OBJECTDETECTION_CLASS_FILTER + Prefs.getModelFilename()).equals(prefKey)) {
            filterClasses = new HashSet<>((Collection<String>) newVal);
        }
    }

    private boolean filterClass(Detector.Recognition result) {
        String label = result.getTitle();
        if (FileSystemUtils.isEmpty(filterClasses))
            return true;
        for (String filter : filterClasses) {
            if (filter.equals(label) || filter.isEmpty())
                return true;
        }
        return false;
    }
}