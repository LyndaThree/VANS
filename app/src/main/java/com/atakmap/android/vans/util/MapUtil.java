package com.atakmap.android.vans.util;

import android.content.Context;

import com.atakmap.android.maps.MapGroup;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.overlay.DefaultMapGroupOverlay;
import com.atakmap.android.vans.plugin.R;

public class MapUtil {
    public static final String MAPGROUP_NAME = "VANS";
    private static MapView mapView;
    private static MapGroup vansMapGroup;

    public static void initMapGroup(Context pluginCtx) {
        mapView = MapView.getMapView();
        vansMapGroup = mapView.getRootGroup().deepFindMapGroup(MAPGROUP_NAME);
        if (vansMapGroup == null) {
            vansMapGroup = mapView.getRootGroup().addGroup(MAPGROUP_NAME);
            mapView.getMapOverlayManager().addMarkersOverlay(
                    new DefaultMapGroupOverlay(mapView, vansMapGroup,
                            "android.resource://" + pluginCtx.getPackageName() + "/" + R.drawable.ic_launcher)
            );
        }
    }

    public static MapGroup getMapGroup() {
        return vansMapGroup;
    }
}
