package com.atakmap.android.vans.klv;

import androidx.annotation.NonNull;

import com.atakmap.android.vans.util.Matrix3D;
import com.atakmap.android.vans.util.Point3D;
import com.atakmap.android.vans.util.Util;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoCalculations;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.map.elevation.ElevationManager;
import com.atakmap.math.PointD;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** The camera's projection over the ground */
public class FieldOfView {
    private static final String TAG = Util.TAG_PREFIX + "FieldOfView";

    public static final double MAX_FOV_DISTANCE = 10000; //Meters

    public PointD tl, tr, br, bl;

    public final AtomicReference<GeoPoint> center = new AtomicReference<>(null);
    public long lastUpdateTime;

    public FieldOfView() {
    }

    public FieldOfView(PointD tl, PointD tr, PointD br, PointD bl) {
        this.tl = tl;
        this.tr = tr;
        this.br = br;
        this.bl = bl;
    }

    @NonNull
    public String toString() {
        return String.format("TL:%s TR:%s BR:%s BL:%s", tl, tr, br, bl);
    }

    private static boolean isValid(PointD point) {
        if (point == null)
            return false;
        return !Double.isNaN(point.x) && !Double.isNaN(point.y);
    }

    public FieldOfView copy() {
        FieldOfView fov = new FieldOfView();
        fov.tl = tl;
        fov.tr = tr;
        fov.br = br;
        fov.bl = bl;
        fov.center.set(center.get());
        fov.lastUpdateTime = lastUpdateTime;
        return fov;
    }

    private static void invalidate(PointD point) {
        if (point == null)
            return;
        point.x = Double.NaN;
        point.y = Double.NaN;
    }

    public boolean isValid() {
        return isValid(tl) && isValid(tr) && isValid(br) && isValid(bl);
    }

    public void invalidate() {
        invalidate(tl);
        invalidate(tr);
        invalidate(br);
        invalidate(bl);
    }

    public static FieldOfView computeFov(GeoPoint dronePos, double gimbalPitch,
                                         double cameraHeading, double vertical_fov, double horizontal_fov) {
        if (dronePos == null || !dronePos.isValid())
            return null;

        FieldOfView fov = new FieldOfView();

        double x = Math.tan(Math.toRadians(horizontal_fov / 2));
        double y = Math.tan(Math.toRadians(vertical_fov / 2));
        double z = -1;

        GeoPoint tl = null, tr = null, br = null, bl = null, center = null;

        try {
            Matrix3D transformMatrix = transformCameraToDrone(gimbalPitch,
                    cameraHeading);
            tr = getProjectionPoint(dronePos, transformMatrix,
                    new Point3D(-x, y, z));
            tl = getProjectionPoint(dronePos, transformMatrix,
                    new Point3D(x, y, z));
            bl = getProjectionPoint(dronePos, transformMatrix,
                    new Point3D(x, -y, z));
            br = getProjectionPoint(dronePos, transformMatrix,
                    new Point3D(-x, -y, z));
            center = getProjectionPoint(dronePos, transformMatrix,
                    new Point3D(0, 0, -1));
        } catch (Exception e) {
            Log.e(TAG, "error", e);
        }

        if (tl == null || tr == null || br == null
                || bl == null) {
            fov.invalidate();
        } else if (dronePos.distanceTo(tl) > MAX_FOV_DISTANCE
                || dronePos.distanceTo(tr) > MAX_FOV_DISTANCE) {
            fov.invalidate();
        } else {
            fov.tl = geoPointToPointD(tl);
            fov.tr = geoPointToPointD(tr);
            fov.br = geoPointToPointD(br);
            fov.bl = geoPointToPointD(bl);

            fov.lastUpdateTime = System.currentTimeMillis();
        }

        if (center == null || dronePos.distanceTo(center) > MAX_FOV_DISTANCE
                || !center.isValid()) {
            fov.center.set(dronePos);
        } else {
            fov.center.set(center);
        }

        return fov;
    }

    public static PointD geoPointToPointD(GeoPoint geoPoint) {
        return new PointD(geoPoint.getLatitude(), geoPoint.getLongitude(),
                geoPoint.getAltitude());
    }

    public static GeoPoint pointDToGeoPoint(PointD pointD) {
        return new GeoPoint(pointD.x, pointD.y, pointD.z);
    }

    /**
     * Get the FOV as a list of corner GeoPoints.
     * @return A list containing the corners GeoPoints in order: TL, TR, BR, BL.
     */
    public List<GeoPoint> getCornersList() {
        if (!isValid()) return null;
        return Arrays.asList(
                pointDToGeoPoint(tl), pointDToGeoPoint(tr),
                pointDToGeoPoint(br), pointDToGeoPoint(bl));
    }

    public static Matrix3D transformDroneToCamera(double pitch, double yaw) {
        Matrix3D rotateYaw = Matrix3D.getRotateZMatrix(yaw);
        Matrix3D rotateRoll = Matrix3D.getPitchMatrix(pitch);
        return rotateRoll.dot(rotateYaw);
    }

    public static Matrix3D transformCameraToDrone(double pitch, double yaw) {
        return transformDroneToCamera(pitch, yaw).transpose();
    }

    public static GeoPoint getProjectionPoint(GeoPoint realDronePosition,
                                              Matrix3D transformMatrix, Point3D vector) {

        double droneAlt = realDronePosition.getAltitude();
        double altAGL = ElevationManager.getElevation(
                realDronePosition.getLatitude(),
                realDronePosition.getLongitude(), null);
        double spoiAGL = altAGL;
        Point3D groundPlaneNormal = new Point3D(0, 0, (droneAlt - altAGL))
                .toUnitVector();
        GeoPoint spi = null;
        //Log.d(TAG, "=========================");
        for (int i = 0; i < 3; ++i) {
            Point3D plane0Ac = new Point3D(0, 0, (altAGL - droneAlt));
            //Log.d(TAG, "plane0Ac:" + plane0Ac);
            Point3D vectorDrone = transformMatrix.transform(vector);
            double intersectD = groundPlaneNormal.dot(plane0Ac)
                    / groundPlaneNormal.dot(vectorDrone);

            if (intersectD >= 0)
                return null;
            vectorDrone = vectorDrone.toUnitVector().scale(intersectD);

            double range = vectorDrone.XYMagnitude();
            if (range > MAX_FOV_DISTANCE)
                return null;
            double bearing = Math
                    .toDegrees(Math.atan2(vectorDrone.x, vectorDrone.y));

            //Log.d(TAG, "rang&bearing (drone):" + bearing +"* "+range+"m");
            spi = GeoCalculations.pointAtDistance(realDronePosition, bearing,
                    range);
            spoiAGL = ElevationManager.getElevation(spi.getLatitude(),
                    spi.getLongitude(), null);
            //Log.d(TAG, "altAGL: " + altAGL + " spoiAGL: " + spoiAGL + " diff: " + (altAGL - spoiAGL));

            // Check to see if the altitude at the spoi and the altitude
            // used to compute the projection are withing a reasonable tolerance
            // if so we're done, if not, adjust the altitude and try again.
            if ((altAGL - spoiAGL) < (altAGL * .10)) {
                break;
            }
            altAGL = spoiAGL;
        }
        return new GeoPoint(spi.getLatitude(), spi.getLongitude(), spoiAGL);
    }

    public boolean hasUniqueCorners() {
        PointD[] points = new PointD[]{tl, tr, br, bl};
        for (int i = 0; i < points.length; i++) {
            for (int j = i + 1; j < points.length; j++) {
                if (points[i].x == points[j].x && points[i].y == points[j].y)
                    return false;
            }
        }
        return true;
    }
}