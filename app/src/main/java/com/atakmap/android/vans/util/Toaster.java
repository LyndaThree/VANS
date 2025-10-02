package com.atakmap.android.vans.util;

import android.widget.Toast;

import com.atakmap.android.maps.MapView;

public class Toaster {
    public static void show(String msg) {
        show(msg, Toast.LENGTH_SHORT);
    }

    public static void show(String msg, int duration) {
        MapView.getMapView().post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MapView.getMapView().getContext(), msg, duration).show();
            }
        });
    }
}