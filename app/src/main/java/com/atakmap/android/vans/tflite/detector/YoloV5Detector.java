package com.atakmap.android.vans.tflite.detector;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Build;

import androidx.annotation.Nullable;

import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.TFLiteException;
import com.atakmap.android.vans.tflite.model.TFLiteModel;
import com.atakmap.android.vans.util.Util;
import com.atakmap.coremap.log.Log;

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
public class YoloV5Detector extends YoloDetector {
    private static final String TAG = "YoloV5Detector";
    boolean elementOrdered = false;

    /**
     * Initializes a native YOLO v5 TensorFlow session for classifying images.
     *
     * @param model TFLite model object
     * @return YOLO v5 Detector object
     * @throws TFLiteException
     */
    public static Detector create(TFLiteModel model) throws TFLiteException {
        try {
            final YoloV5Detector detector = new YoloV5Detector();
            detector.labels = model.labelVector;
            detector.setUpInputDimensions(model.metaExtractor);
            detector.setUpOutputElements(model.metaExtractor);
            Interpreter.Options options = detector.createDetectorOptions();
            detector.interpreter = new Interpreter(model.byteBuffer, options);
            return detector;
        } catch (Throwable e) {
            throw new TFLiteException("Error setting up YoloV5Detector", e);
        }
    }

    private YoloV5Detector() {
        super();
    }


    public void setNumThreads(int num_threads) {
        if (interpreter != null) new Interpreter.Options().setNumThreads(num_threads);
    }

    @Override
    public void setUseNNAPI(boolean isChecked) {
        if (interpreter != null) new Interpreter.Options().setUseNNAPI(isChecked);
    }

    @Override
    protected void setUpInputDimensions(MetadataExtractor metadataExtractor) {
        int[] inputShape = metadataExtractor.getInputTensorShape(0);
        if (inputShape.length == 4) {
            inputWidth = inputShape[1];
            inputHeight = inputShape[2];
        }
    }

    @Override
    protected void setUpOutputElements(MetadataExtractor metadataExtractor) {
        //There are different output shapes [ 1, x, y] or [1, y, x]
        // Where x will be labels size + 5 and y the number of elements.
        int[] outputShape = metadataExtractor.getOutputTensorShape(0);
        elementOrdered = outputShape[1] > outputShape[2];
        if (elementOrdered) {
            numChannels = outputShape[2];
            numElements = outputShape[1];
        } else {
            numChannels = outputShape[1];
            numElements = outputShape[2];
        }
    }

    @Override
    public List<BoundingBox> detect(Bitmap frame) {
        ByteBuffer inputBuffer = setUpInput(frame);
        final float[][][] bboxes = (float[][][]) setUpOutput();
        interpreter.run(inputBuffer, bboxes);
        return processOutputData(frame, bboxes);
    }

    @Override
    protected Object setUpOutput() {
        final int[] shape = interpreter.getOutputTensor(0).shape();
        return new float[shape[0]][shape[1]][shape[2]];
    }

    /**
     * Because we're handling two possible different output shape cases our processing is more involved.
     * Since we're accessing a 2 dimensions we change their index values based on whether or not we're
     * element ordered. The one index stays the same through the processing. Acting as the box index.
     * While the second index is what we use to traverse the data. 2 Step process. Check the label
     * probabilities. If it passes the threshold, then build the bounding box.
     * @param frame
     * @param output
     * @return
     */
    @Override
    protected List<BoundingBox> processOutputData(Bitmap frame, Object output) {
        ArrayList<BoundingBox> detections = new ArrayList<>();
        final int labelOffset = numChannels - labels.size();
        final float[][][] bboxes = (float[][][]) output;
        int dimensionA;  //We use these to access the output array in different ways based on if we're element ordered
        int dimensionB;
        for (int element = 0; element < numElements; element++) {
            if (elementOrdered) {
                dimensionA = element;
                dimensionB = BOUNDING_BOX_INDEXES.BB_CONF.ordinal();
            } else {
                dimensionB = element;
                dimensionA = BOUNDING_BOX_INDEXES.BB_CONF.ordinal();
            }
            float bbConfidence = bboxes[0][dimensionA][dimensionB];
            //Here we get the label probabilities
            float highestLabelProbability = confidenceThreshold;
            int bestLabelIndex = -1;
            for (int label = 0; label < labels.size(); label++) {
                if (elementOrdered) {
                    dimensionB = label + labelOffset;
                } else {
                    dimensionA = label + labelOffset;
                }
                //The first 4 or 5 elements are the bounding box info. So we start at the offset to
                // access the label probabilities.
                float labelProbability = bboxes[0][dimensionA][dimensionB];
                if (labelProbability >= highestLabelProbability) {
                    bestLabelIndex = label;
                    highestLabelProbability = labelProbability;
                }
            }
            if (bestLabelIndex != -1) {
                float score = highestLabelProbability;
                if (labelOffset == 5) {
                    //If we have 5 not labels in our channels, then the 5th is the overall
                    // confidence of the bounding box. We multiply that by our highest label confidence
                    // to get the full score.
                    score *= bbConfidence;
                }
                if (score > confidenceThreshold) {
                    //Passed the threshold, now get the bounding box data
                    final String label = labels.get(bestLabelIndex);
                    final float[] bbCoordArray = new float[4];
                    //The 4 coords are accessed sequentially x,y,w,h
                    for (int i = 0; i < 4; i++) {
                        if (elementOrdered) {
                            dimensionB = BOUNDING_BOX_INDEXES.X.ordinal() + i;
                        } else {
                            dimensionA = BOUNDING_BOX_INDEXES.X.ordinal() + i;
                        }
                        bbCoordArray[i] = bboxes[0][dimensionA][dimensionB];
                    }
                    BoundingBox box = buildBox(frame, bbCoordArray[0], bbCoordArray[1],
                            bbCoordArray[2], bbCoordArray[3], score, bestLabelIndex, label);
                    detections.add(box);
                }
            }
        }
        return detections;
    }

    private BoundingBox buildBox(Bitmap bitmap, float cx, float cy, float w, float h, float score, int labelIndex, String label) {
        float x1 = Math.max(0, cx - w / 2);
        float y1 = Math.max(0, cy - h / 2);
        float x2 = Math.min(bitmap.getWidth() - 1, cx + w / 2);
        float y2 = Math.min(bitmap.getHeight() - 1, cy + h / 2);
        return new BoundingBox(x1, y1, x2, y2, w, h, score, labelIndex, label);
    }
}