package com.atakmap.android.vans.tflite.detector;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.RectF;

import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.TFLiteException;
import com.atakmap.android.vans.tflite.env.ImageUtils;
import com.atakmap.android.vans.tflite.model.TFLiteModel;

import org.jetbrains.annotations.NotNull;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.metadata.MetadataExtractor;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Vector;

import kotlin.jvm.internal.Intrinsics;

public class YoloDetector implements Detector {

    private final String TAG = "YoloDetector";

    TFLiteModel model;
    Interpreter interpreter;
    Vector<String> labels = new Vector<>();
    float confidenceThreshold;

    int inputWidth = 0;
    int inputHeight = 0;
    int numChannels = 0;//This is the bb data + num of labels
    int numElements = 0;//How many cells are in the output

    public YoloDetector() {
        Prefs.getSharedPrefs().registerOnSharedPreferenceChangeListener(this);
        onSharedPreferenceChanged(Prefs.getSharedPrefs(),
                Prefs.PREF_OBJECTDETECTION_MIN_CONFIDENCE + Prefs.getModelFilename());
    }

    @Override
    public List<Recognition> recognizeImage(Bitmap bitmap) {
        if (interpreter == null ||
                inputWidth == 0 ||
                inputHeight == 0 ||
                numChannels == 0 ||
                numElements == 0) {
            return null;
        }

        ArrayList<Recognition> recognitions = new ArrayList<>();
        if (bitmap == null)
            return recognitions;
        List<BoundingBox> boxes = detect(bitmap);
        if (boxes == null || boxes.isEmpty())
            return recognitions;

        boxes = applyNMS(boxes);
        for (int i = 0; i < boxes.size(); i++) {
            BoundingBox bb = boxes.get(i);
            RectF rect = new RectF(Math.max(0, bb.x1 * bitmap.getWidth()),
                    Math.max(0, bb.y1 * bitmap.getHeight()),
                    Math.min(bitmap.getWidth() - 1, bb.x2 * bitmap.getWidth()),
                    Math.min(bitmap.getHeight() - 1, bb.y2 * bitmap.getHeight()));
            Recognition recognition = new Recognition(String.valueOf(i), bb.clsName, bb.cnf, rect, bb.cls);
            recognitions.add(recognition);
        }
        return recognitions;
    }

    //Override in children
    public List<BoundingBox> detect(Bitmap frame) {
        return null;
    }

    private List<BoundingBox> applyNMS(List<BoundingBox> boxes) {
        List<BoundingBox> selectedBoxes = new ArrayList<>();
        boxes.sort(Collections.reverseOrder(new Comparator<BoundingBox>() {
            @Override
            public int compare(BoundingBox o1, BoundingBox o2) {
                return Float.compare(o1.cnf, o2.cnf);
            }
        }));
        while (!boxes.isEmpty()) {
            BoundingBox first = boxes.get(0);
            selectedBoxes.add(first);
            boxes.remove(first);
            Iterator<BoundingBox> iterator = boxes.iterator();
            while (iterator.hasNext()) {
                BoundingBox nextBox = iterator.next();
                float iou = calculateIOU(first, nextBox);
                float ITERATOR_IOU = 0.5f;
                if (iou >= ITERATOR_IOU) {
                    iterator.remove();
                }
            }
        }
        return selectedBoxes;
    }

    private float calculateIOU(BoundingBox box1, BoundingBox box2) {
        float x1 = Math.max(box1.x1, box2.x1);
        float y1 = Math.max(box1.y1, box2.y1);
        float x2 = Math.max(box1.x2, box2.x2);
        float y2 = Math.max(box1.y2, box2.y2);
        float intersectionArea = Math.max(0f, x2 - x1) * Math.max(0f, y2 - y1);
        float box1Area = box1.w * box1.h;
        float box2Area = box2.w * box2.h;
        return intersectionArea / (box1Area + box2Area - intersectionArea);
    }

    @Override
    public int getModelInputSize() {
        return inputWidth;
    }

    @Override
    public void enableStatLogging(boolean debug) {}

    @Override
    public String getStatString() {
        return "";
    }

    @Override
    public void close() {
        if (interpreter != null)
            interpreter.close();
        interpreter = null;
        Prefs.getSharedPrefs().unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void setNumThreads(int numThreads) {}

    @Override
    public void setUseNNAPI(boolean isChecked) {}

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        if (key == null)
            return;
        if (key.equals(Prefs.PREF_OBJECTDETECTION_MIN_CONFIDENCE + Prefs.getModelFilename())) {
            confidenceThreshold = sharedPreferences.getFloat(key, DEFAULT_CONFIDENCE);
        }
    }

    protected Interpreter.Options createDetectorOptions(){
        final int NUM_THREADS = 1;
        Interpreter.Options options = (new Interpreter.Options());
        options.setNumThreads(NUM_THREADS);
        return options;
    }

    protected void setUpInputDimensions(MetadataExtractor metadataExtractor){}

    protected void setUpOutputElements(MetadataExtractor metadataExtractor){}

    protected ByteBuffer setUpInput(Bitmap frame) {
        return ImageUtils.preProcessImageData(frame, inputWidth, inputHeight);
    }

    protected Object setUpOutput() {
        //Override in subclasses
        throw new TFLiteException("Detector Output not initialized");
    }

    protected List<BoundingBox> processOutputData(Bitmap frame, Object output) {
        //Override in subclasses
        throw new TFLiteException("Detector Output not processed");
    }

    public enum BOUNDING_BOX_INDEXES {
        X, Y, W, H, BB_CONF
    }

    public static class BoundingBox {
        public final float x1;
        public final float y1;
        public final float x2;
        public final float y2;
        public final float w;
        public final float h;
        public final float cnf;
        public final int cls;
        @NotNull
        public final String clsName;

        public BoundingBox(float x1, float y1, float x2, float y2, float w, float h, float cnf, int cls, @NotNull String clsName) {
            Intrinsics.checkNotNullParameter(clsName, "clsName");
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.w = w;
            this.h = h;
            this.cnf = cnf;
            this.cls = cls;
            this.clsName = clsName;
        }
    }

    @Override
    public float getObjThresh() {
        return confidenceThreshold;
    }
}
