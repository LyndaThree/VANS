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

import com.atakmap.math.Matrix;

import java.util.Locale;

public class Matrix3D {

    public final Matrix matrix;

    public Matrix3D() {
        matrix = Matrix.getIdentity();
    }

    //Yaw
    public static Matrix3D getRotateZMatrix(double angleDegrees) {
        double angleRad = Math.toRadians(angleDegrees);
        Matrix3D rotateZ = new Matrix3D();
        rotateZ.set(0, 0, Math.cos(angleRad));
        rotateZ.set(0, 1, -Math.sin(angleRad));
        rotateZ.set(0, 2, 0);

        rotateZ.set(1, 0, Math.sin(angleRad));
        rotateZ.set(1, 1, Math.cos(angleRad));
        rotateZ.set(1, 2, 0);

        rotateZ.set(2, 0, 0);
        rotateZ.set(2, 1, 0);
        rotateZ.set(2, 2, 1);
        return rotateZ;
    }

    //Pitch
    public static Matrix3D getRotateYMatrix(double angleDegrees) {
        double angleRad = Math.toRadians(angleDegrees);
        Matrix3D rotateY = new Matrix3D();
        rotateY.set(0, 0, Math.cos(angleRad));
        rotateY.set(0, 1, 0);
        rotateY.set(0, 2, Math.sin(angleRad));

        rotateY.set(1, 0, 0);
        rotateY.set(1, 1, 1);
        rotateY.set(1, 2, 0);

        rotateY.set(2, 0, -Math.sin(angleRad));
        rotateY.set(2, 1, 0);
        rotateY.set(2, 2, Math.cos(angleRad));
        return rotateY;
    }

    public static Matrix3D getPitchMatrix(double pitchAngleDegrees) {
        //This has sin and cos swapped, to make the way we track pitch work.
        //0 straight ahead, -90 is straight down, 90 straight up.

        Matrix3D rotatePitch = new Matrix3D();
        double pitch = Math.toRadians(pitchAngleDegrees);
        rotatePitch.set(0, 0, 1);
        rotatePitch.set(0, 1, 0);
        rotatePitch.set(0, 2, 0);

        rotatePitch.set(1, 0, 0);
        rotatePitch.set(1, 1, Math.sin(pitch));
        rotatePitch.set(1, 2, -Math.cos(pitch));

        rotatePitch.set(2, 0, 0);
        rotatePitch.set(2, 1, Math.cos(pitch));
        rotatePitch.set(2, 2, Math.sin(pitch));
        return rotatePitch;
    }

    //Roll
    public static Matrix3D getRotateXMatrix(double angleDegrees) {

        Matrix3D rotateX = new Matrix3D();
        double angleRad = Math.toRadians(angleDegrees);
        rotateX.set(0, 0, 1);
        rotateX.set(0, 1, 0);
        rotateX.set(0, 2, 0);

        rotateX.set(1, 0, 0);
        rotateX.set(1, 1, Math.cos(angleRad));
        rotateX.set(1, 2, -Math.sin(angleRad));

        rotateX.set(2, 0, 0);
        rotateX.set(2, 1, Math.sin(angleRad));
        rotateX.set(2, 2, Math.cos(angleRad));
        return rotateX;
    }

    public void set(int i, int j, double v) {
        matrix.set(i, j, v);
    }

    public double get(int i, int j) {
        return matrix.get(i, j);
    }

    public Matrix3D transpose() {
        Matrix3D ret = new Matrix3D();
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                ret.set(i, j, get(j, i));
            }
        }
        return ret;
    }

    public Point3D transform(Point3D src) {
        Point3D ret = new Point3D(0, 0, 0);
        matrix.transform(src, ret);
        return ret;
    }

    public Matrix3D dot(Matrix3D arg) {
        Matrix3D ret = new Matrix3D();
        Matrix a = matrix;
        Matrix b = arg.matrix;

        ret.set(0, 0, (a.get(0, 0) * b.get(0, 0)) + (a.get(0, 1) * b.get(1, 0))
                + (a.get(0, 2) * b.get(2, 0)));
        ret.set(0, 1, (a.get(0, 0) * b.get(0, 1)) + (a.get(0, 1) * b.get(1, 1))
                + (a.get(0, 2) * b.get(2, 1)));
        ret.set(0, 2, (a.get(0, 0) * b.get(0, 2)) + (a.get(0, 1) * b.get(1, 2))
                + (a.get(0, 2) * b.get(2, 2)));

        ret.set(1, 0, (a.get(1, 0) * b.get(0, 0)) + (a.get(1, 1) * b.get(1, 0))
                + (a.get(1, 2) * b.get(2, 0)));
        ret.set(1, 1, (a.get(1, 0) * b.get(0, 1)) + (a.get(1, 1) * b.get(1, 1))
                + (a.get(1, 2) * b.get(2, 1)));
        ret.set(1, 2, (a.get(1, 0) * b.get(0, 2)) + (a.get(1, 1) * b.get(1, 2))
                + (a.get(1, 2) * b.get(2, 2)));

        ret.set(2, 0, (get(2, 0) * arg.get(0, 0)) + (get(2, 1) * arg.get(1, 0))
                + (get(2, 2) * arg.get(2, 0)));
        ret.set(2, 1, (get(2, 0) * arg.get(0, 1)) + (get(2, 1) * arg.get(1, 1))
                + (get(2, 2) * arg.get(2, 1)));
        ret.set(2, 2, (get(2, 0) * arg.get(0, 2)) + (get(2, 1) * arg.get(1, 2))
                + (get(2, 2) * arg.get(2, 2)));

        return ret;
    }

    public static Matrix3D rpyRot(double roll, double pitch, double yaw) {
        Matrix3D ret = new Matrix3D();
        roll = Math.toRadians(roll);
        pitch = Math.toRadians(pitch);
        yaw = Math.toRadians(yaw);

        ret.set(0, 0, Math.cos(yaw)*Math.cos(pitch));
        ret.set(0, 1, (Math.cos(yaw)*Math.sin(pitch)*Math.sin(roll))-(Math.sin(yaw)*Math.cos(roll)));
        ret.set(0, 2, (Math.cos(yaw)*Math.sin(pitch)*Math.cos(roll))+(Math.sin(yaw)*Math.sin(roll)));

        ret.set(1, 0,  Math.sin(yaw)*Math.cos(pitch));
        ret.set(1, 1, (Math.sin(yaw)*Math.sin(pitch)*Math.sin(roll))+(Math.cos(yaw)*Math.cos(roll)));
        ret.set(1, 2, (Math.sin(yaw)*Math.sin(pitch)*Math.cos(roll))-(Math.cos(yaw)*Math.sin(roll)));

        ret.set(2, 0, Math.sin(pitch)*-1);
        ret.set(2, 1, Math.cos(pitch)*Math.sin(roll));
        ret.set(2, 2, Math.cos(pitch)*Math.cos(roll));

        return ret;
    }

    @Override @NonNull
    public String toString() {
        Locale l = Locale.getDefault();
        return String.format(l, "[%.3f,%.3f,%.3f]\n", get(0, 0), get(0, 1),
                get(0, 2)) +
                String.format(l, "[%.3f,%.3f,%.3f]\n", get(1, 0), get(1, 1),
                        get(1, 2)) +
                String.format(l, "[%.3f,%.3f,%.3f]", get(2, 0), get(2, 1),
                        get(2, 2));
    }

}
