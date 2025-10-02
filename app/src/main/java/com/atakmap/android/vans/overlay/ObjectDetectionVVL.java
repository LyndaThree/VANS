package com.atakmap.android.vans.overlay;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.util.Log;
import android.view.View;
import android.widget.RelativeLayout;

import com.atakmap.android.maps.MapView;
import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.android.vans.klv.KLVProcessor;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.ObjectDetectionManager;
import com.atakmap.android.vans.tflite.TFLiteUtil;
import com.atakmap.android.vans.tflite.dialog.ConfigEditDialog;
import com.atakmap.android.vans.tflite.model.TFLiteConfig;
import com.atakmap.android.vans.tflite.overlay.OverlayView;
import com.atakmap.android.vans.util.BitmapProvider;
import com.atakmap.android.video.BitmapFrameRequestCallback;
import com.atakmap.android.video.ConnectionEntry;
import com.atakmap.android.video.VideoViewLayer;
import com.partech.pgscmedia.frameaccess.DecodedMetadataItem;
import com.partech.pgscmedia.frameaccess.KLVData;

import java.util.Map;

public class ObjectDetectionVVL extends VideoViewLayer {
    private static final String TAG =  VANSPlugin.PREFIX + "ObjectDetectorVVL";
    private static final String LAYER_ID = TAG;

    private final Context pluginCtx;
    private final ObjectDetectionManager detectionManager;
    private final OverlayView detectionView;
    private final KLVProcessor klvProcessor;
    private final KLVItem klvItem;

    public ObjectDetectionVVL(Context pluginCtx, View overlayView) {
        super(LAYER_ID, overlayView,
                new RelativeLayout.LayoutParams(
                        RelativeLayout.LayoutParams.MATCH_PARENT,
                        RelativeLayout.LayoutParams.MATCH_PARENT));

        this.pluginCtx = pluginCtx;

        detectionManager = ObjectDetectionManager.getInstance();
        detectionView = overlayView.findViewById(R.id.detection_view);

        klvItem = new KLVItem();
        klvProcessor = new KLVProcessor();
        klvProcessor.addKLVListener(klvItem);

        initMenu(overlayView);
    }

    private void initMenu(View overlayView) {
        View menuBtn = overlayView.findViewById(R.id.menu_btn);
        ObjectDetectionMenu menu = new ObjectDetectionMenu(overlayView.getContext(), menuBtn);
        menu.setMenuActions(new ObjectDetectionMenu.MenuActions() {
            @Override
            public boolean toggleDetection(boolean newCheckState) {
                String currentModelFilename = Prefs.getString(Prefs.OBJECT_DETECTION_MODEL_FILENAME);

                Context dialogCtx = MapView.getMapView().getContext();

                String configFilename = TFLiteUtil.getConfigFilename(currentModelFilename);
                if (newCheckState && !TFLiteUtil.assetOrFileExists(pluginCtx.getAssets(), configFilename)) {
                    TFLiteUtil.showMissingConfigPrompt(pluginCtx, dialogCtx, currentModelFilename, new ConfigEditDialog.ConfigEditCallback() {
                        @Override
                        public void editFinalized(TFLiteConfig config) {
                            Prefs.edit()
                                    .putBoolean(Prefs.OBJECT_DETECTION_ENABLED, true)
                                    .apply();
                        }
                    });
                } else {
                    Prefs.edit()
                            .putBoolean(Prefs.OBJECT_DETECTION_ENABLED, newCheckState)
                            .apply();
                }

                return true;
            }

            @Override
            public boolean selectModel() {
                Context dialogCtx = MapView.getMapView().getContext();
                TFLiteUtil.showModelSelectDialog(pluginCtx, dialogCtx);
                return true;
            }

            @Override
            public boolean importModel() {
                Context dialogCtx = MapView.getMapView().getContext();
                TFLiteUtil.showModelImportDialog(pluginCtx, dialogCtx);
                return true;
            }

            @Override
            public boolean deleteModel() {
                Context dialogCtx = MapView.getMapView().getContext();
                TFLiteUtil.showModelDeleteDialog(dialogCtx);
                return true;
            }
        });

        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                menu.show();
            }
        });
    }

    private void stopDetection() {
        Prefs.edit().putBoolean(Prefs.OBJECT_DETECTION_ENABLED, false).apply();
        klvProcessor.removeKLVListener(klvItem);
    }

    @Override
    public void start(ConnectionEntry connectionEntry, boolean hasMetadata) {
        super.start(connectionEntry, hasMetadata);
        stopDetection();
        detectionManager.initDetector(pluginCtx, detectionView, bitmapProvider, klvItem);
        klvProcessor.addKLVListener(klvItem);
    }

    @Override
    public void stop(ConnectionEntry connectionEntry) {
        super.stop(connectionEntry);
        stopDetection();
    }

    @Override
    public void error(ConnectionEntry connectionEntry) {
        super.error(connectionEntry);
        stopDetection();
    }

    @Override
    public void metadataChanged(KLVData rawData, Map<DecodedMetadataItem.MetadataItemIDs, DecodedMetadataItem> items) {
        super.metadataChanged(rawData, items);
        klvProcessor.updateMetadata(items);
    }

    @Override
    public void setViewMatrix(Matrix matrix) {
        super.setViewMatrix(matrix);
        detectionView.setViewMatrix(matrix);
    }

    // Don't override the VideoViewLayer implementation of dispose; it's called whenever the video player is stopped
    public void disposeFinal() {
        if (detectionManager != null)
            detectionManager.dispose();
    }

    private Bitmap bitmap = null;
    private boolean waiting = false;
    private final BitmapProvider bitmapProvider = new BitmapProvider() {

        @Override
        public boolean startup() { return true; }

        @Override
        public Bitmap getBitmap() {
            if (ObjectDetectionVVL.this.waiting) {
                Log.d(TAG, "waiting...");
                return null;
            }
            ObjectDetectionVVL.this.requestBitmapFrame(new BitmapFrameRequestCallback() {
                @Override
                public void frameReady(Bitmap bitmap) {
                    ObjectDetectionVVL.this.bitmap = Bitmap.createBitmap(bitmap);
                    ObjectDetectionVVL.this.waiting = false;
                }

                @Override
                public void frameNotAvailable() {
                    Log.d(TAG, "video stopped");
                    ObjectDetectionVVL.this.waiting = false;
                }
            });
            ObjectDetectionVVL.this.waiting = true;
            return ObjectDetectionVVL.this.bitmap;
        }

        @Override
        public void shutdown() {}
    };
}