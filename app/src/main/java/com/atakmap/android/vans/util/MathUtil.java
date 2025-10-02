package com.atakmap.android.vans.util;

import android.graphics.Bitmap;
import android.util.Rational;

import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.klv.FieldOfView;
import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.math.Matrix;
import com.atakmap.math.PointD;

public class MathUtil {
    private static final String TAG = VANSPlugin.PREFIX + "MathUtil";

    private static final double EARTH_RADIUS = 6378137.0; // Earth’s radius, sphere

    public static class GPoint {
        public double lat;
        public double lon;
        public double alt;

        public GPoint(double lat, double lon, double alt) {
            this.lat = lat;
            this.lon = lon;
            this.alt = alt;
        }

        public GPoint(GeoPoint p) {
            this.lat = p.getLatitude();
            this.lon = p.getLongitude();
            this.alt = p.getAltitude();
        }
    }

    public static class BoxD {
        public int width;
        public int height;

        public BoxD(int width, int height) {
            this.width = width;
            this.height = height;
        }

        public static BoxD fromBitmap(Bitmap bitmap) {
            return new BoxD(bitmap.getWidth(), bitmap.getHeight());
        }
    }


    // Adapted from http://www.edwilliams.org/avform.htm#LL
    public static double calculateHeading(GPoint src, GPoint tgt) {
        double
                lat1 = Math.toRadians(src.lat),
                lon1 = Math.toRadians(src.lon),
                lat2 = Math.toRadians(tgt.lat),
                lon2 = Math.toRadians(tgt.lon);

        double headingRad = Math.atan2(
                Math.sin(lon2 - lon1) * Math.cos(lat2),
                Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(lon2 - lon1)
        ) % (2 * Math.PI);

        return Math.toDegrees(headingRad);
    }

    public static double calculatePitch(GPoint src, GPoint tgt) {
        double sideA = calculateDistance(src, tgt);
        if (sideA < 0) {
            // We don't care about directionality on ground for pitch.
            sideA = -1 * sideA;
        }
        double sideB = src.alt - tgt.alt;
        if (sideB == 0) {
            sideB = 1;
        }
        double tilt;
        // Note: For tilt horizon is 0deg, below horizon is negative, above is positive.
        if (sideB < 0) {
            //
            //          /|
            //   |    /  |
            //   |  /    | sideB
            //   |/a2    |
            //   |-------|
            //   | sideA
            //   |
            //   |
            sideB = tgt.alt - src.alt;
            double a2 = Math.atan2(sideB, sideA);
            tilt = Math.toDegrees(a2);

        } else {
            //
            //     //      a
            //     //      |\
            //     //      |  \   sideC
            //     //sideB |    \
            //     //      |      \
            //     //    c --------- b
            //     //        sideA
            double a = Math.atan2(sideA, sideB);
            tilt = Math.toDegrees(a) - 90.0;
        }
        return tilt;
    }

    // Adapted from http://www.edwilliams.org/avform.htm#LL
    public static double calculateDistance(GPoint src, GPoint tgt) {
        double
                lat1 = Math.toRadians(src.lat),
                lon1 = Math.toRadians(src.lon),
                lat2 = Math.toRadians(tgt.lat),
                lon2 = Math.toRadians(tgt.lon);

        double d = 2 * Math.asin(Math.sqrt(
                Math.pow(Math.sin((lat2 - lat1) / 2), 2)
                        + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin((lon2 - lon1) / 2), 2)));

        return d * EARTH_RADIUS;
    }

    public static GeoPoint boxPointToGeoPoint(PointD p, BoxD box, KLVItem klvItem, boolean useDted) {
        int x = (int) p.x;
        int y = (int) p.y;
        int maxX = box.width;
        int maxY = box.height;

        GeoPoint target = null;

        try {
            Point3D pointVector = pointToFovDelta(p, box, klvItem);

            target = FieldOfView.getProjectionPoint(klvItem.getFrameCenterPosition(),
                    FieldOfView.transformCameraToDrone(
                            klvItem.sensorAbsPitch,
                            klvItem.sensorAbsYaw),
                    pointVector);

            if (target != null && target.isValid())
                return target;

        } catch (Exception e) {
            Log.e(TAG, "Error computing screen-to-geo-point by angle", e);
        }

        FieldOfView fov = klvItem.fov;
        if (fov != null && fov.isValid() && fov.hasUniqueCorners()) {
            PointD translatedPoint = Matrix.mapQuads(
                            new PointD(0, 0),
                            new PointD(maxX, 0),
                            new PointD(maxX, maxY),
                            new PointD(0, maxY),
                            fov.tl, fov.tr, fov.br, fov.bl)
                    .transform(new PointD(x, y), null);

            target = new GeoPoint(translatedPoint.x, translatedPoint.y);

            //Interpolate the altitude of the point from the four corners.
            //The assumption here is that the closer the target is to one of the corners,
            //the more similar its altitude will be to that corner.

            //Based on this assumption, we interpolate altitude between on the two closest corners.

            GeoPoint[] fovs = new GeoPoint[] {
                    FieldOfView.pointDToGeoPoint(fov.tl),
                    FieldOfView.pointDToGeoPoint(fov.tr),
                    FieldOfView.pointDToGeoPoint(fov.br),
                    FieldOfView.pointDToGeoPoint(fov.bl)
            };

            int closestCornerIdx = 0;
            int secondClosestCornerIdx = 1;
            double closestDist = target.distanceTo(fovs[0]);
            double secondClosestDist = Double.MAX_VALUE;
            //Start loop at second corner because we init with first corner being closest.
            for (int i = 1; i < fovs.length; i++) {
                double curDist = target.distanceTo(fovs[i]);
                if (curDist <= closestDist) {
                    secondClosestDist = closestDist;
                    closestDist = curDist;
                    secondClosestCornerIdx = closestCornerIdx;
                    closestCornerIdx = i;
                } else if (curDist <= secondClosestDist) {
                    secondClosestDist = curDist;
                    secondClosestCornerIdx = i;
                }
            }

            double sumDist = closestDist + secondClosestDist;
            //Note: we multiply by the distance percent to the OTHER point
            //Since if we are 100% distance away from the other point, we are on this point.
            double estimatedAlt = secondClosestDist / sumDist * fovs[closestCornerIdx].getAltitude()
                    + closestDist / sumDist * fovs[secondClosestCornerIdx].getAltitude();

            if (useDted) {
                GeoPoint point = klvItem.getPosition();
                MathUtil.GPoint src = new MathUtil.GPoint(point);
                MathUtil.GPoint tgt = new MathUtil.GPoint(
                        translatedPoint.x, translatedPoint.y, estimatedAlt);

                //Get the azimuth and pitch to target so that
                //we can project a line for ground intersection.
                double yaw = MathUtil.calculateHeading(src, tgt);
                double pitch = MathUtil.calculatePitch(src, tgt);
                target = FieldOfView.getProjectionPoint(point,
                        FieldOfView.transformCameraToDrone(pitch, yaw),
                        new Point3D(0, 0, -1));
            } else {
                target = new GeoPoint(target.getLatitude(), target.getLongitude(), estimatedAlt);
            }
        } else {
            Log.w(TAG, "Missing four corners, cannot georectify clicked point.");
        }
        return target;
    }

    private static Point3D pointToFovDelta(PointD p, BoxD box, KLVItem klvItem) {
        int x = (int) p.x;
        int y = (int) p.y;
        int maxX = box.width;
        int maxY = box.height;

        try {
            if (klvItem.hfov > 0 && klvItem.vfov > 0) {
                double ratioY = .5 - (y / (float) maxY);
                double ratioX = .5 - (x / (float) maxX);
                return new Point3D(
                        Math.tan(Math.toRadians(ratioX * klvItem.hfov)),
                        Math.tan(Math.toRadians(ratioY * klvItem.vfov)),
                        -1);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error computing FOV angular delta", e);
        }

        return new Point3D(-1, -1, -1);
    }

    public static Rational calculateRational(double d) {
        int j = 1, num;
        do {
            j = j * 10;
        } while ((d * j) % 10 != 0);
        j = j / 10;
        num = (int) (d * j);
        return new Rational(num, j);
    }

    public static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}
