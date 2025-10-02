package com.atakmap.android.vans;

import android.content.Context;
import android.util.Log;

import com.atak.plugins.impl.PluginContextProvider;
import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.vans.overlay.ObjectDetectionVVL;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.util.MapUtil;
import com.atakmap.android.vans.util.Util;
import com.atakmap.android.video.VideoDropDownReceiver;

import gov.tak.api.plugin.IPlugin;
import gov.tak.api.plugin.IServiceController;

public class VANSPlugin implements IPlugin {
    public static final String NAME = "VANS";
    public static final String PREFIX = NAME + "/";
    private static final String TAG = PREFIX + "VANSPlugin";

    private final MapView mapView;
    private Context pluginCtx;

    private ObjectDetectionVVL objectDetectionVVL;
    private Prefs prefs;

    public VANSPlugin(IServiceController serviceController) {
        mapView = MapView.getMapView();

        final PluginContextProvider ctxProvider = serviceController.getService(PluginContextProvider.class);
        if (ctxProvider == null) {
            Log.e(TAG, "PluginContextProvider is null");
            return;
        }

        pluginCtx = ctxProvider.getPluginContext();
        pluginCtx.setTheme(R.style.ATAKPluginTheme);
    }

    private void init() {
        if (pluginCtx == null) {
            Log.e(TAG, "Cannot start plugin: plugin context is null");
            return;
        }

        prefs = new Prefs(mapView.getContext(), pluginCtx);

        objectDetectionVVL = new ObjectDetectionVVL(pluginCtx, PluginLayoutInflater.inflate(pluginCtx, R.layout.detector_overlay));
        VideoDropDownReceiver.registerVideoViewLayer(objectDetectionVVL);

        MapUtil.initMapGroup(pluginCtx);
    }

    private void dispose() {
        if (objectDetectionVVL != null) {
            VideoDropDownReceiver.unregisterVideoViewLayer(objectDetectionVVL);
            objectDetectionVVL.disposeFinal();
        }

        if (prefs != null)
            prefs.dispose();
    }

    @Override
    public void onStart() {
        init();
    }

    @Override
    public void onStop() {
        dispose();
    }
}
