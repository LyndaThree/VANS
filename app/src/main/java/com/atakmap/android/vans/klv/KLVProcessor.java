package com.atakmap.android.vans.klv;

import com.atakmap.android.vans.util.Matrix3D;
import com.atakmap.android.vans.util.Point3D;
import com.atakmap.android.vans.util.Util;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.conversion.EGM96;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.map.elevation.ElevationData;
import com.atakmap.map.elevation.ElevationManager;
import com.atakmap.math.PointD;
import com.partech.pgscmedia.consumers.KLVConsumer;
import com.partech.pgscmedia.frameaccess.DecodedMetadataItem;
import com.partech.pgscmedia.frameaccess.KLVData;
import com.partech.pgscmedia.frameaccess.MediaMetadataDecoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class KLVProcessor implements KLVConsumer {
    private static final String TAG =  Util.TAG_PREFIX + "KLVProcessor";

    private static final double NaN = Double.NaN;

    private final MediaMetadataDecoder metadataDecoder;
    private final ElevationManager.QueryParameters params;

    private final Object klvLock = new Object();

    public KLVProcessor() {
        metadataDecoder = new MediaMetadataDecoder();
        params = new ElevationManager.QueryParameters();
        params.elevationModel = ElevationData.MODEL_TERRAIN;
        params.interpolate = true;
    }

    @Override
    public void mediaKLVData(KLVData data) {
        Map<DecodedMetadataItem.MetadataItemIDs, DecodedMetadataItem> items = null;

        try {
            metadataDecoder.decode(data);
            items = metadataDecoder.getCurrentItems();
        } catch (Exception e) {
            Log.d(TAG, "error occurred during klv decoding", e);
        }

        updateMetadata(items);
    }

    public void updateMetadata(Map<DecodedMetadataItem.MetadataItemIDs, DecodedMetadataItem> items) {
        if (items == null)
            return;

        String
                platformDesignation = null,
                platformTailNumber = null,
                missionID = null;

        double
                sensorLat = NaN, sensorLon = NaN,
                sensorAltHAE = NaN, sensorAltMSL = NaN,
                sensorHFOV = NaN, sensorVFOV = NaN,
                sensorRelativeYaw = NaN,
                sensorRelativePitch = NaN,
                sensorRelativeRoll = NaN,

                frameCenterLon = NaN, frameCenterLat = NaN,
                frameCenterAltHAE = NaN, frameCenterAltMSL = NaN,

                platformHeading = NaN,
                platformPitch = NaN,
                platformRoll = NaN,

                tlLat = NaN, tlLon = NaN,
                trLat = NaN, trLon = NaN,
                brLat = NaN, brLon = NaN,
                blLat = NaN, blLon = NaN;

        synchronized (klvLock) {
            for (Map.Entry<DecodedMetadataItem.MetadataItemIDs, DecodedMetadataItem> e : items.entrySet()) {
                if (e != null && e.getKey() != null) {
                    switch (e.getKey()) {
                        case METADATA_ITEMID_PLATFORM_HEADING_ANGLE: {
                            platformHeading = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_PLATFORM_PITCH_ANGLE: {
                            platformPitch = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_PLATFORM_ROLL_ANGLE: {
                            platformRoll = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_PLATFORM_DESIGNATION: {
                            platformDesignation = (String) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_PLATFORM_TAIL_NUMBER: {
                            platformTailNumber = (String) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_MISSION_ID:
                            missionID = (String) e.getValue().getValue();
                            break;
                        case METADATA_ITEMID_SENSOR_LATITUDE: {
                            sensorLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_LONGITUDE: {
                            sensorLon = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_ELLIPSOID_HEIGHT: {
                            sensorAltHAE = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_TRUE_ALTITUDE: {
                            sensorAltMSL = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_HORIZONTAL_FIELD_OF_VIEW: {
                            sensorHFOV = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_VERTICAL_FIELD_OF_VIEW: {
                            sensorVFOV = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_RELATIVE_AZIMUTH_ANGLE: {
                            sensorRelativeYaw = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_RELATIVE_ELEVATION_ANGLE: {
                            sensorRelativePitch = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_SENSOR_RELATIVE_ROLL_ANGLE: {
                            sensorRelativeRoll = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_FRAME_CENTER_LATITUDE: {
                            frameCenterLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_FRAME_CENTER_LONGITUDE: {
                            frameCenterLon = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_FRAME_CENTER_HEIGHT_ABOVE_ELLIPSOID: {
                            frameCenterAltHAE = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_FRAME_CENTER_ELEVATION: {
                            frameCenterAltMSL = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_TARGET_WIDTH: {
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LATITUDE_POINT_1: {
                            tlLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LONGITUDE_POINT_1: {
                            tlLon = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LATITUDE_POINT_2: {
                            trLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LONGITUDE_POINT_2: {
                            trLon = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LATITUDE_POINT_3: {
                            brLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LONGITUDE_POINT_3: {
                            brLon = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LATITUDE_POINT_4: {
                            blLat = (Double) e.getValue().getValue();
                            break;
                        }
                        case METADATA_ITEMID_CORNER_LONGITUDE_POINT_4: {
                            blLon = (Double) e.getValue().getValue();
                            break;
                        }
                        default:
                    }
                }
            }

            metadataDecoder.clear();

            if (items.size() == 0 || listeners.size() == 0) return;

            if (platformDesignation != null || platformTailNumber != null || missionID != null) {
                fireIdentifierUpdate(platformDesignation, platformTailNumber, missionID);
            }

            double sensorAlt = getHAE(sensorLat, sensorLon, sensorAltHAE, sensorAltMSL);
            if (!Util.anyAreNaN(sensorLat, sensorLon)) {
                firePositionUpdate(sensorLat, sensorLon, sensorAlt);
            }

            double frameCenterAlt = getHAE(frameCenterLat, frameCenterLon, frameCenterAltHAE, frameCenterAltMSL);
            if (!Util.anyAreNaN(frameCenterLat, frameCenterLon)) {
                fireFrameCenterUpdate(frameCenterLat, frameCenterLon, frameCenterAlt);
            }

            FieldOfView fov = null;

            if (!Util.anyAreNaN(tlLat, tlLon, trLat, trLon, brLat, brLon, blLat, blLon)) {
                double  fovAlt = GeoPoint.isAltitudeValid(frameCenterAlt) ? frameCenterAlt : 0,
                        elev;

                elev = ElevationManager.getElevation(tlLat, tlLon, params);
                PointD tl = new PointD(tlLat, tlLon, GeoPoint.isAltitudeValid(elev) ? elev : fovAlt);

                elev = ElevationManager.getElevation(trLat, trLon, params);
                PointD tr = new PointD(trLat, trLon, GeoPoint.isAltitudeValid(elev) ? elev : fovAlt);

                elev = ElevationManager.getElevation(brLat, brLon, params);
                PointD br = new PointD(brLat, brLon, GeoPoint.isAltitudeValid(elev) ? elev : fovAlt);

                elev = ElevationManager.getElevation(blLat, blLon, params);
                PointD bl = new PointD(blLat, blLon, GeoPoint.isAltitudeValid(elev) ? elev : fovAlt);

                fov = new FieldOfView(tl, tr, br, bl);
            }

            fireFOVUpdate(fov, sensorHFOV, sensorVFOV);

            double sensorAbsYaw = NaN, sensorAbsPitch = NaN, sensorAbsRoll = NaN;

            if (!Util.anyAreNaN(platformPitch, platformHeading, platformRoll,
                    sensorRelativePitch, sensorRelativeYaw, sensorRelativeRoll)) {
                Matrix3D platformMtx = Matrix3D.rpyRot(-platformRoll, -platformPitch, platformHeading),
                        sensorMtx = Matrix3D.rpyRot(-sensorRelativeRoll, -sensorRelativePitch, sensorRelativeYaw),
                        globalMtx = platformMtx.dot(sensorMtx);
                Point3D sensorVector = globalMtx.transform(Point3D.UNIT_VECTOR);

                sensorAbsYaw = sensorVector.azimuth();
                sensorAbsPitch = sensorVector.inclination();
                sensorAbsRoll = platformRoll + sensorRelativeRoll; // TODO is this good?
            } else {
                if (!Util.anyAreNaN(sensorLat, sensorLon, sensorAlt, frameCenterLat, frameCenterLon, frameCenterAlt)) {
                    GeoPoint sensorLocation = new GeoPoint(sensorLat, sensorLon, sensorAlt);
                    sensorAbsYaw = sensorLocation.bearingTo(new GeoPoint(frameCenterLat, frameCenterLon, frameCenterAlt));
                }
                if (!Util.anyAreNaN(platformPitch, sensorRelativePitch)) {
                    sensorAbsPitch = platformPitch + sensorRelativePitch;
                }
                if (!Util.anyAreNaN(platformRoll, sensorRelativeRoll)) {
                    sensorAbsRoll = platformRoll + sensorRelativeRoll; // TODO is this good?
                }
            }

            fireAttitudeUpdate(
                    platformHeading, platformPitch, platformRoll,
                    sensorAbsYaw, sensorAbsPitch, sensorAbsRoll);

            fireSensorRelativeAttitudeUpdate(sensorRelativeYaw, sensorRelativePitch, sensorRelativeRoll);
        }
    }

    private double getHAE(double lat, double lon, double altHAE, double altMSL) {
        if (GeoPoint.isAltitudeValid(altHAE)) return altHAE;

        if (!GeoPoint.isAltitudeValid(altMSL)) {
            // TODO: This method seems to return a wildly incorrect value, better for now
            //  to just return NaN and not update the stored value for a few frames
            // double alt = ElevationManager.getElevation(lat, lon, params);
            // if (GeoPoint.isAltitudeValid(alt))
            //     return alt;
            return Double.NaN;
        } else {
            return EGM96.getHAE(lat, lon, altMSL);
        }
    }


    public interface KLVListener {
        void onIdentifierUpdated(String designation, String tailNumber, String missionID);
        void onPositionUpdated(double lat, double lon, double alt);
        void onAttitudeUpdated(double heading, double pitch, double roll,
                               double sensorAbsYaw, double sensorAbsPitch, double sensorAbsRoll);
        void onSensorRelativeAttitudeUpdated(double sensorRelYaw, double sensorRelPitch, double sensorRelRoll);
        void onFOVUpdated(FieldOfView fov, double hfov, double vfov);
        void onFrameCenterUpdated(double lat, double lon, double alt);
    }

    private final List<KLVListener> listeners = new ArrayList<>();

    public void addKLVListener(KLVListener l) {
        listeners.add(l);
    }

    public void removeKLVListener(KLVListener l) {
        listeners.remove(l);
    }

    void fireIdentifierUpdate(String designation, String tailNumber, String missionID) {
        for (KLVListener l : listeners)
            l.onIdentifierUpdated(designation, tailNumber, missionID);
    }

    void firePositionUpdate(double lat, double lon, double alt) {
        for (KLVListener l : listeners)
            l.onPositionUpdated(lat, lon, alt);
    }

    void fireAttitudeUpdate(double heading, double pitch, double roll,
                            double sensorAbsYaw, double sensorAbsPitch, double sensorAbsRoll) {
        for (KLVListener l : listeners)
            l.onAttitudeUpdated(heading, pitch, roll, sensorAbsYaw, sensorAbsPitch, sensorAbsRoll);
    }

    void fireSensorRelativeAttitudeUpdate(double sensorRelYaw, double sensorRelPitch, double sensorRelRoll) {
        for (KLVListener l : listeners)
            l.onSensorRelativeAttitudeUpdated(sensorRelYaw, sensorRelPitch, sensorRelRoll);
    }

    void fireFOVUpdate(FieldOfView fov, double hfov, double vfov) {
        for (KLVListener l : listeners)
            l.onFOVUpdated(fov, hfov, vfov);
    }

    void fireFrameCenterUpdate(double lat, double lon, double alt) {
        for (KLVListener l : listeners)
            l.onFrameCenterUpdated(lat, lon, alt);
    }
}