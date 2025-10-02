package com.atakmap.android.vans.klv;

import com.atakmap.android.vans.util.Util;
import com.atakmap.coremap.maps.coords.GeoPoint;

public class KLVItem implements KLVProcessor.KLVListener {
    private static final String TAG = Util.TAG_PREFIX + "KLVItem";

    private static final double NaN = Double.NaN;
    private static boolean notNaN(double d) { return !Double.isNaN(d); }

    public FieldOfView fov = null;

    public String
            designation = null,
            tailNumber = null,
            missionID = null;

    public double
            lat = NaN, lon = NaN, alt = NaN,
            fcLat = NaN, fcLon = NaN, fcAlt = NaN,
            heading = NaN,
            pitch = NaN,
            roll = NaN,
            sensorAbsYaw = NaN,
            sensorAbsPitch = NaN,
            sensorAbsRoll = NaN,
            sensorRelYaw = NaN,
            sensorRelPitch = NaN,
            sensorRelRoll = NaN,
            hfov = NaN,
            vfov = NaN;

    public KLVItem() {}

    public GeoPoint getPosition() {
        return new GeoPoint(lat, lon, alt);
    }

    public GeoPoint getFrameCenterPosition() {
        return new GeoPoint(fcLat, fcLon, fcAlt);
    }

    @Override
    public void onIdentifierUpdated(String designation, String tailNumber, String missionID) {
        if (designation != null) this.designation = designation;
        if (tailNumber != null) this.tailNumber = tailNumber;
        if (missionID != null) this.missionID = missionID;
    }

    @Override
    public void onPositionUpdated(double lat, double lon, double alt) {
        if (notNaN(lat)) this.lat = lat;
        if (notNaN(lon)) this.lon = lon;
        if (notNaN(alt)) this.alt = alt;
    }

    @Override
    public void onAttitudeUpdated(double heading, double pitch, double roll,
                                  double sensorAbsYaw, double sensorAbsPitch, double sensorAbsRoll) {
        if (notNaN(heading)) this.heading = heading;
        if (notNaN(pitch)) this.pitch = pitch;
        if (notNaN(roll)) this.roll = roll;
        if (notNaN(sensorAbsYaw)) this.sensorAbsYaw = sensorAbsYaw;
        if (notNaN(sensorAbsPitch)) this.sensorAbsPitch = sensorAbsPitch;
        if (notNaN(sensorAbsRoll)) this.sensorAbsRoll = sensorAbsRoll;
    }

    @Override
    public void onSensorRelativeAttitudeUpdated(double sensorRelYaw, double sensorRelPitch, double sensorRelRoll) {
        if (notNaN(sensorRelYaw)) this.sensorRelYaw = sensorRelYaw;
        if (notNaN(sensorRelPitch)) this.sensorRelPitch = sensorRelPitch;
        if (notNaN(sensorRelRoll)) this.sensorRelRoll = sensorRelRoll;
    }

    @Override
    public void onFOVUpdated(FieldOfView fov, double hfov, double vfov) {
        if (fov != null) this.fov = fov;
        if (notNaN(vfov)) this.vfov = vfov;
        if (notNaN(hfov)) this.hfov = hfov;
    }

    @Override
    public void onFrameCenterUpdated(double lat, double lon, double alt) {
        if (notNaN(lat)) this.fcLat = lat;
        if (notNaN(lon)) this.fcLon = lon;
        if (notNaN(alt)) this.fcAlt = alt;
    }
}