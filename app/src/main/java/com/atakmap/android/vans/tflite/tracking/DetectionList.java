package com.atakmap.android.vans.tflite.tracking;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Vibrator;
import android.text.TextUtils;
import android.widget.Toast;

import com.atakmap.android.cot.CotMapComponent;
import com.atakmap.android.image.quickpic.QuickPicReceiver;
import com.atakmap.android.importexport.CotEventFactory;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Marker;
import com.atakmap.android.user.PlacePointTool;
import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.klv.KLVItem;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.util.FileUtil;
import com.atakmap.android.vans.util.MapUtil;
import com.atakmap.android.vans.util.Toaster;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

public class DetectionList implements Prefs.PrefChangedListener {
    private static final String TAG = VANSPlugin.PREFIX + "DetectionList";

    private boolean shouldDropMarker, shouldBroadcastMarker, shouldVibrate;

    private static final Paint paint = new Paint();
    static {
        paint.setColor(Color.RED);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.0f);
    }

    public final ArrayList<Detection> detectionList = new ArrayList<>();

    public DetectionList() {
        shouldDropMarker = Prefs.getBoolean(Prefs.OBJECT_DETECTION_MAPSHOT_ENABLED);
        shouldBroadcastMarker = Prefs.getBoolean(Prefs.OBJECT_DETECTION_MAPSHOT_BROADCAST);
        shouldVibrate = Prefs.getBoolean(Prefs.OBJECT_DETECTION_VIBRATE);
        Prefs.addPrefChangedListener(this,
                Prefs.OBJECT_DETECTION_MAPSHOT_ENABLED,
                Prefs.OBJECT_DETECTION_MAPSHOT_BROADCAST,
                Prefs.OBJECT_DETECTION_VIBRATE);
    }

    public void add(GeoPoint geoPoint, Detector.Recognition rec, Bitmap bitmap, KLVItem klvItem) {
        if (geoPoint == null)
            return;
        Detection d = new Detection();
        d.point = geoPoint;
        d.recognition = rec;
        if(klvItem.fov != null) {
            d.fieldOfView = klvItem.fov.copy();
        }

        boolean found = false;
        for (Detection search : detectionList) {
            if (search.equals(d)) {
                found = true;
                search.update(geoPoint, rec);
                break;
            }
        }
        if (!found) {
            detectionList.add(d);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawRect(rec.getLocation(), paint);

            if (shouldDropMarker)
                dropMapshotMarker(d, bitmap, klvItem);

            if (shouldVibrate) {
                Vibrator vib = (Vibrator) MapView.getMapView().getContext()
                        .getSystemService(Context.VIBRATOR_SERVICE);
                if (vib != null)
                    vib.vibrate(500);
            }
        }
    }

    public void dispose() {
        for (Detection search : detectionList)
            search.dispose();

        Prefs.removePrefChangedListener(this);
    }

    public void dropMapshotMarker(Detection d, Bitmap bitmap, KLVItem klvItem) {

        String uid = UUID.randomUUID().toString();
        String imgPath = FileUtil.getPicSavePath("map", uid);
        File imageFile = new File(imgPath);

        try (FileOutputStream outputStream = new FileOutputStream(imageFile)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream);
            outputStream.flush();
        } catch (Exception e) {
            Toaster.show("Mapshot failed: " + e.getLocalizedMessage(), Toast.LENGTH_LONG);
            Log.e(TAG, "Mapshot failed", e);
            return;
        }

        String errorMsg = FileUtil.addEXIFData(imgPath, klvItem);
        if (!TextUtils.isEmpty(errorMsg)) {
            Toaster.show("Mapshot failed, EXIF error: " + errorMsg, Toast.LENGTH_LONG);
            return;
        }

        if (!dropMarker(uid, d)) {
            Toaster.show("Mapshot failed: could not drop marker.", Toast.LENGTH_LONG);
        }
    }

    private boolean dropMarker(String markerUID, Detection detection) {

        if (detection.point == null) {
            Toaster.show("Unable to drop map marker for picture (no GPS?)", Toast.LENGTH_LONG);
            return false;
        }

        PlacePointTool.MarkerCreator markerCreator = new PlacePointTool.MarkerCreator(detection.point);
        markerCreator.setUid(markerUID);
        markerCreator.showCotDetails(false);
        markerCreator.setType(QuickPicReceiver.QUICK_PIC_IMAGE_TYPE);

        Marker marker = markerCreator.placePoint();
        if (marker == null)
            return false;

        // uncomment to set a custom title,
        // otherwise it will use the point dropper naming scheme.
        marker.setTitle(String.format(Locale.getDefault(), "%s %.0f%%",
                detection.recognition.getTitle(), detection.recognition.getConfidence() * 100));

        marker.setMetaBoolean("removable", true);
        marker.persist(MapView.getMapView().getMapEventDispatcher(), null, this.getClass());

        MapUtil.getMapGroup().addItem(marker);

        if (shouldBroadcastMarker)
            CotMapComponent.getExternalDispatcher().dispatch(CotEventFactory.createCotEvent(marker));

        return true;
    }

    @Override
    public void onPrefChanged(String prefKey, Object newVal) {
        boolean b = (boolean) newVal;
        switch (prefKey) {
            case Prefs.OBJECT_DETECTION_MAPSHOT_ENABLED: shouldDropMarker = b; break;
            case Prefs.OBJECT_DETECTION_MAPSHOT_BROADCAST: shouldBroadcastMarker = b; break;
            case Prefs.OBJECT_DETECTION_VIBRATE: shouldVibrate = b; break;
        }
    }
}
