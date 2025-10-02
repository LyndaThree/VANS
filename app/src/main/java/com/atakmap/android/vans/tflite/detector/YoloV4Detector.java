package com.atakmap.android.vans.tflite.detector;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Build;
import android.util.Log;

import androidx.annotation.Nullable;

import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.TFLiteException;
import com.atakmap.android.vans.tflite.model.TFLiteModel;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.nnapi.NnApiDelegate;
import org.tensorflow.lite.support.metadata.MetadataExtractor;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Vector;

/**
 * Wrapper for frozen detection models trained using the Tensorflow Object Detection API. You can find training code
 * <a href="https://github.com/tensorflow/models/tree/master/research/object_detection">here</a>.
 * <br>
 * To use pretrained models in the API or convert to TF Lite models, please see docs for details
 * (<a href="https://github.com/tensorflow/models/blob/master/research/object_detection/g3doc/running_on_mobile_tensorflowlite.md#running-our-model-on-android">Running TFLite on Android</a>,
 * <a href="https://github.com/tensorflow/models/blob/master/research/object_detection/g3doc/tf2_detection_zoo.md">Detection Model Zoo</a>)
 */
public class YoloV4Detector extends YoloDetector {
    private static final String TAG = "YoloV4Detector";
    private boolean isTiny = true;

    /**
     * Initializes a native YOLO v4 TensorFlow session for classifying images.
     *
     * @param model TFLite model object
     * @return YOLO v4 Detector object
     * @throws TFLiteException
     */
    public static Detector create(TFLiteModel model) throws TFLiteException {
        try {
            final YoloV4Detector detector = new YoloV4Detector();

            detector.labels = model.labelVector;
            detector.setUpInputDimensions(model.metaExtractor);
            detector.isTiny = model.config.isTiny;
            detector.setUpOutputElements(model.metaExtractor);
            Interpreter.Options options = detector.createDetectorOptions();
            detector.interpreter = new Interpreter(model.byteBuffer, options);

            return detector;
        } catch (Throwable e) {
            throw new TFLiteException("Error setting up YoloV4Detector", e);
        }
    }

    private YoloV4Detector() {
        super();
    }

    @Override
    protected void setUpInputDimensions(MetadataExtractor metadataExtractor) {
        int[] inputShape = metadataExtractor.getInputTensorShape(0);
        if (inputShape.length == 4) {
            inputWidth = inputShape[1];
            inputHeight = inputShape[1];
        }
    }

    @Override
    protected void setUpOutputElements(MetadataExtractor metadataExtractor) {
        calculateNumberOfElements();
        numChannels = labels.size();
    }

    @Override
    public List<BoundingBox> detect(Bitmap frame) {
        Object[] inputArray = {setUpInput(frame)};
        HashMap<Integer, Object> outputMap = (HashMap<Integer, Object>) setUpOutput();
        interpreter.runForMultipleInputsOutputs(inputArray, outputMap);
        return processOutputData(frame, outputMap);
    }

    @Override
    protected Object setUpOutput() {
        HashMap<Integer, Object> outputMap = new HashMap<>();
        outputMap.put(0, new float[1][numElements][4]);
        outputMap.put(1, new float[1][numElements][labels.size()]);
        return outputMap;
    }

    /**
     * Yolo Output comes in two arrays. The first contains the bounding box coords. The second
     * holds the confidence for each of the labels. Here we construct our detections from these two
     * arrays.
     * @param frame
     * @param output
     * @return
     */
    @Override
    protected List<BoundingBox> processOutputData(Bitmap frame, Object output) {
        HashMap<Integer, Object> outputMap = (HashMap<Integer, Object>) output;
        float[][][] bboxes = (float[][][]) outputMap.get(0);
        float[][][] labelMap = (float[][][]) outputMap.get(1);
        List<BoundingBox> detections = new ArrayList<>();
        for (int element = 0; element < numElements; element++) {
            float bestLabelConfidence = confidenceThreshold;
            int bestLabelIndex = -1;
            for (int label = 0; label < labels.size(); label++) {
                float labelConf = labelMap[0][element][label];
                if (labelConf >= bestLabelConfidence) {
                    bestLabelConfidence = labelConf;
                    bestLabelIndex = label;
                }
            }
            if (bestLabelIndex != -1) {
                if (bestLabelConfidence > confidenceThreshold) {
                    final String label = labels.get(bestLabelIndex);
                    final float cx = bboxes[0][element][BOUNDING_BOX_INDEXES.X.ordinal()];
                    final float cy = bboxes[0][element][BOUNDING_BOX_INDEXES.Y.ordinal()];
                    final float w = bboxes[0][element][BOUNDING_BOX_INDEXES.W.ordinal()];
                    final float h = bboxes[0][element][BOUNDING_BOX_INDEXES.H.ordinal()];
                    float x1 = (cx - (w / 2f)) / frame.getWidth();
                    float y1 = (cy - (h / 2f)) / frame.getHeight();
                    float x2 = (cx + (w / 2f)) / frame.getWidth();
                    float y2 = (cy + (h / 2f)) / frame.getHeight();
                    detections.add(new BoundingBox(x1, y1, x2, y2, w, h, bestLabelConfidence, bestLabelIndex, label));
                }
            }
        }
        return detections;
    }

    /**
     * A Neural Network is essentially a giant math function. It takes in numbers and transforms them
     * based on weights derived from the training process. In this function we are calculating the last step
     * of this transformation process. In the YoloV4 Model,the output is reduced by 8 to the level power.
     * There are 3 levels. You can think of it as going over the image with a finer and then finer comb.
     * Tiny YoloV4 is slightly different. It only has 2 of these reduction layers, so the output is a little smaller.
     * These results of these reductions are then summed and multiplied by the size of the pixels color value RGB 3.
     */
    private void calculateNumberOfElements() {
        //The Tiny model only has two output heads, so we only reduce the input twice.
        //            800/32    800/16
        //TINY = 3 * (25 * 25 + 50 * 50) = 9375
        //            800/32    800/16      800/8
        //FULL = 3 * (25 * 25 + 50 * 50 + 100 * 100) = 39375
        final int RGB_SIZE = 3;
        final int OUTPUT_HEAD_1 = 8;
        final int OUTPUT_HEAD_2 = 16;
        final int OUTPUT_HEAD_3 = 32;
        int[] reductions;
        if (isTiny) {
            reductions = new int[]{inputWidth / OUTPUT_HEAD_2, inputWidth / OUTPUT_HEAD_3};
        } else {
            reductions = new int[]{ inputWidth / OUTPUT_HEAD_1, inputWidth / OUTPUT_HEAD_2, inputWidth / OUTPUT_HEAD_3};
        }
        int sum = 0;
        for (int i : reductions) {
            sum += i * i;
        }
        sum *= RGB_SIZE;
        numElements = sum;
    }
}