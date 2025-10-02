/*
 *  Copyright 2020 PAR Government Systems
 *
 *  Unlimited Rights:
 *  PAR Government retains ownership rights to this software.  The Government has Unlimited Rights
 *  to use, modify, reproduce, release, perform, display, or disclose this
 *  software as identified in the purchase order contract. Any
 *  reproduction of computer software or portions thereof marked with this
 *  legend must also reproduce the markings. Any person who has been provided
 *  access to this software must be aware of the above restrictions.
 *
 */

package com.atakmap.android.vans.util;

import androidx.annotation.NonNull;

import com.atakmap.math.PointD;

import java.util.Locale;

public class Point3D extends PointD {
    public static final Point3D UNIT_VECTOR = new Point3D(1,0,0);
    public Point3D(double x, double y, double z) {
        super(x, y, z);
    }

    public Point3D(PointD arg) {
        super(arg.x, arg.y, arg.z);
    }

    public Point3D toUnitVector() {
        double m = Math.sqrt(Math.pow(x, 2) + Math.pow(y, 2) + Math.pow(z, 2));
        return new Point3D(x / m, y / m, z / m);
    }

    public Point3D scale(double s) {
        return new Point3D(x * s, y * s, z * s);
    }

    public double dot(Point3D arg) {
        return (x * arg.x) + (y * arg.y) + (z * arg.z);
    }

    @Override @NonNull
    public String toString() {
        return String.format(Locale.getDefault(), "(%.3f,%.3f,%.3f)",x,y,z);
    }

    public double XYMagnitude() {
        return Math.sqrt(Math.pow(x, 2) + Math.pow(y, 2));
    }

    public double XYZMagnitude() {
        return Math.sqrt(Math.pow(x, 2) + Math.pow(y, 2) + Math.pow(z, 2));
    }

    public double azimuth() {
        return Math.toDegrees(Math.signum(y)*Math.acos(x/XYMagnitude()))%360;
    }

    //Returns inclination in UASTool oriented negative degrees from horizon
    public double inclination() {
        return (Math.toDegrees(Math.acos(z/XYZMagnitude()))-90)*-1;
    }

    public static double headingDistance(double start, double stop) {

        double startX = Math.sin(Math.toRadians(start));
        double startY = Math.cos(Math.toRadians(start));
        double stopX = Math.sin(Math.toRadians(stop));
        double stopY = Math.cos(Math.toRadians(stop));

        double degx = Math.round(Math.toDegrees(Math.atan2(startX,startY)));
        double degy = Math.round(Math.toDegrees(Math.atan2(stopX,stopY)));

        double ret = degy-degx;
        if(ret < -180)
            return ret+360;
        if(ret > 180)
            return ret-360;
        return ret;

    }
}
