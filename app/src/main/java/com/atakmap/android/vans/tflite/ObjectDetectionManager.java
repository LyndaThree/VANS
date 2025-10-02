package com.atakmap.android.vans.tflite;

import android.content.Context;

import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.android.vans.tflite.overlay.OverlayView;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.util.BitmapProvider;
import com.atakmap.android.vans.util.Util;

public class ObjectDetectionManager implements Prefs.PrefChangedListener {
    private static final String TAG = Util.TAG_PREFIX + "MLManager";

    private static ObjectDetectionManager INSTANCE = null;
    public static ObjectDetectionManager getInstance() {
        if (INSTANCE == null)
            INSTANCE = new ObjectDetectionManager();
        return INSTANCE;
    }

    private ObjectDetectionProcess detectionProcess = null;

    private boolean enabled;
    private long interval;

    private ObjectDetectionManager() {
        Prefs.setEnabled(false);

        enabled = false;
        interval = Prefs.getInt(Prefs.OBJECT_DETECTION_INTERVAL);

        Prefs.addPrefChangedListener(this,
                Prefs.OBJECT_DETECTION_ENABLED,
                Prefs.OBJECT_DETECTION_INTERVAL);
    }


    /* *** *** DETECTOR MANAGEMENT *** *** */

    public void initDetector(Context pluginCtx, OverlayView detectorView, BitmapProvider bitmapProvider, KLVItem klvItem) {
        if (detectorView == null || bitmapProvider == null) return;

        if (detectionProcess != null) {
            detectionProcess.stop();
            detectionProcess.dispose();
        }

        detectionProcess = new ObjectDetectionProcess(pluginCtx, detectorView, interval, bitmapProvider, klvItem);
    }

    private void startDetection() {
        if (!enabled || detectionProcess == null || detectionProcess.isRunning()) return;
        detectionProcess.start();
    }

    private void stopDetection() {
        if (detectionProcess == null) return;
        if (detectionProcess.isRunning()) {
            detectionProcess.stop();
        }
    }

    public void restartDetection() {
        if (detectionProcess == null) return;
        detectionProcess.restartIfRunning();
    }

    public void dispose() {
        stopDetection();
        if (detectionProcess != null)
            detectionProcess.dispose();
        Prefs.removePrefChangedListener(this);
    }


    /* *** *** DETECTOR PREFERENCES *** *** */

    private void updateEnabled() {
        if (enabled) {
            startDetection();
        } else {
            stopDetection();
        }
    }

    private void updateInterval() {
        if (detectionProcess == null) return;
        detectionProcess.updateInterval(interval);
        if (enabled)
            detectionProcess.restartIfRunning();
    }

    @Override
    public void onPrefChanged(String prefKey, Object newVal) {
        switch (prefKey) {
            case Prefs.OBJECT_DETECTION_ENABLED: {
                enabled = (boolean) newVal;
                updateEnabled();
                break;
            }
            case Prefs.OBJECT_DETECTION_INTERVAL: {
                interval = (int) newVal;
                updateInterval();
                break;
            }
        }
    }
}