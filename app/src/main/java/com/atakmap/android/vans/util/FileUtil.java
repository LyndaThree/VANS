package com.atakmap.android.vans.util;

import android.location.Location;
import android.text.TextUtils;
import android.util.Rational;

import androidx.exifinterface.media.ExifInterface;

import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.klv.ExifConstants;
import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.coremap.filesystem.FileSystemUtils;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.conversion.EGM96;
import com.atakmap.coremap.maps.conversion.GeomagneticField;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.time.CoordinatedTime;

import org.json.JSONObject;

import java.io.File;
import java.util.Date;

public class FileUtil {
    private static final String TAG = VANSPlugin.PREFIX + "FileUtil";

    public static String getPicSavePath(String prefix, String uid) {
        File file = FileSystemUtils.getItem("attachments/" + uid);
        if (!file.exists() && !file.mkdirs())
            Log.w(TAG, "Unable to make the attachment directory");

        return new File(file,
                sanitizeForWinTAK(VANSPlugin.NAME + "_" + prefix + "_" + Util.getDateTime() + ".jpg"))
                .toString();
    }

    /**
     * Removes any characters unfit for WinTAK and replaces with dash.
     *
     * @param s The String to sanitize for WinTAK
     * @return String The new sanitized String.
     */
    public static String sanitizeForWinTAK(String s) {
        return TextUtils.isEmpty(s) ? s : s.trim().replaceAll(":", "-");
    }

    public static String addEXIFData(String imageFilePath, KLVItem klvItem) {
        String errorMessage = null;

        if (klvItem == null) {
            Log.d(TAG, "Null VideoKLVInfo in addEXIFData()");
            return "Null VideoKLVInfo adding EXIF data";
        }

        GeoPoint point = klvItem.getFrameCenterPosition();
        if (point == null) {
            Log.d(TAG, "Null GeoPoint in addEXIFData()");
            return "Null GeoPoint adding EXIF data";
        }

        try {
            ExifInterface exif = new ExifInterface(imageFilePath);
            exif.setAttribute(ExifInterface.TAG_DATETIME, Util.getDateTime());
            exif.setAttribute(ExifInterface.TAG_MAKE, VANSPlugin.NAME);

            String callsign = Util.atakCallsign();
            if (TextUtils.isEmpty(callsign))
                callsign = "Unknown";

            exif.setAttribute(ExifInterface.TAG_MODEL, callsign);

            Rational ratAlt = new Rational((int) EGM96.getMSL(point), 1);
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, ratAlt.toString());
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, "0");

            double lat = point.getLatitude();
            double lon = point.getLongitude();

            String[] latHMS = Location.convert(Math.abs(lat), Location.FORMAT_SECONDS)
                    .replace(',','.')
                    .split(":");

            String[] lonHMS = Location.convert(Math.abs(lon), Location.FORMAT_SECONDS)
                    .replace(',','.')
                    .split(":");

            Rational
                    latH = new Rational(Integer.parseInt(latHMS[0]), 1),
                    latM = new Rational(Integer.parseInt(latHMS[1]), 1),
                    latS = MathUtil.calculateRational(Double.parseDouble(latHMS[2])),
                    lonH = new Rational(Integer.parseInt(lonHMS[0]), 1),
                    lonM = new Rational(Integer.parseInt(lonHMS[1]), 1),
                    lonS = MathUtil.calculateRational(Double.parseDouble(lonHMS[2]));

            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE,  latH + "," + latM + "," + latS);
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, lonH + "," + lonM + "," + lonS);

            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF,  lat > 0 ? "N" : "S");
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, lon > 0 ? "E" : "W");

            Rational rational = new Rational((int) klvItem.sensorAbsYaw, 1);
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, rational.toString());
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "M");

            Date d = CoordinatedTime.currentDate();
            GeomagneticField gmf = new GeomagneticField(
                    (float) point.getLatitude(), (float) point.getLongitude(),
                    (float) EGM96.getMSL(point), d.getTime());

            //write extras data as JSON object
            JSONObject obj = new JSONObject();
            obj.put(ExifConstants.IMAGE_PITCH_EXIF, klvItem.sensorAbsPitch);
            obj.put(ExifConstants.IMAGE_ROLL_EXIF, klvItem.sensorAbsRoll);
            obj.put(ExifConstants.HORIZONTAL_FOV_EXIF, klvItem.hfov);
            obj.put(ExifConstants.VERTICAL_FOV_EXIF, klvItem.vfov);

            Double inclination = gmf.getInclination();
            if (Double.isNaN(inclination))
                inclination = 0d;

            obj.put(ExifConstants.INCLINATION_EXIF, inclination);

            String comment = obj.toString();
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, comment);

            exif.saveAttributes();
        } catch (Exception e) {
            Log.d(TAG, "Exception in addEXIFData(): ", e);
            errorMessage = e.getLocalizedMessage();
        }

        return errorMessage;
    }
}