package com.atakmap.android.vans.tflite.tracking;

import com.atakmap.android.maps.Marker;
import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.klv.FieldOfView;
import com.atakmap.coremap.maps.coords.GeoPoint;

public class Detection {
    public GeoPoint point;
    public Detector.Recognition recognition;
    public Marker marker;
    public FieldOfView fieldOfView;

    public boolean equals(Detection d) {
        return d.point.distanceTo(point) < 15
                && recognition.getTitle().equals(d.recognition.getTitle());
    }

    public void update(GeoPoint gp, Detector.Recognition rec) {
        point = gp;
        //marker.setPoint(gp);
        recognition = rec;
        //marker.setTitle(String.format("%s %.2f%%", recognition.getTitle(), recognition.getConfidence()));
    }

    public void dispose() {
    }
}
