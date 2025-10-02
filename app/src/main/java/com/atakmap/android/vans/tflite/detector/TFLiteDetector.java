package com.atakmap.android.vans.tflite.detector;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Trace;

import androidx.annotation.Nullable;

import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.model.TFLiteModel;

import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.task.vision.detector.Detection;
import org.tensorflow.lite.task.vision.detector.ObjectDetector;
import org.tensorflow.lite.task.vision.detector.ObjectDetector.ObjectDetectorOptions;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper for frozen detection models trained using the Tensorflow Object Detection API: -
 * https://github.com/tensorflow/models/tree/master/research/object_detection where you can find the
 * training code.
 *
 * <p>To use pretrained models in the API or convert to TF Lite models, please see docs for details:
 * -
 * https://github.com/tensorflow/models/blob/master/research/object_detection/g3doc/tf1_detection_zoo.md
 * -
 * https://github.com/tensorflow/models/blob/master/research/object_detection/g3doc/tf2_detection_zoo.md
 * -
 * https://github.com/tensorflow/models/blob/master/research/object_detection/g3doc/running_on_mobile_tensorflowlite.md#running-our-model-on-android
 *
 * <p>For more information about Metadata and associated fields (eg: `labels.txt`), see <a
 * href="https://www.tensorflow.org/lite/convert/metadata#read_the_metadata_from_models">Read the
 * metadata from models</a>
 */
public class TFLiteDetector implements Detector {

    /** Only return this many results. */
    private static final int NUM_DETECTIONS = 10;

    private static final int TF_OD_API_INPUT_SIZE = 800;
    private float objThresh;

    private final MappedByteBuffer modelBuffer;

    /** An instance of the driver class to run model inference with Tensorflow Lite. */
    private ObjectDetector objectDetector;

    /** Builder of the options used to config the ObjectDetector. */
    private final ObjectDetectorOptions.Builder optionsBuilder;

    /**
     * Initializes a native TensorFlow session for classifying images.
     *
     * <p>{@code labelFilename}, {@code inputSize}, and {@code isQuantized}, are NOT required, but to
     * keep consistency with the implementation using the TFLite Interpreter Java API. See <a
     * href="https://github.com/tensorflow/examples/blob/master/lite/examples/object_detection/android/lib_interpreter/src/main/java/org/tensorflow/lite/examples/detection/tflite/TFLiteObjectDetectionAPIModel.java">lib_interpreter</a>.
     *
     * @param model TFLite model object
     * @return Detector object
     */
    public static Detector create(TFLiteModel model) {
        return new TFLiteDetector(model);
    }

    private TFLiteDetector(TFLiteModel model) {
        this.modelBuffer = model.byteBuffer;

        optionsBuilder = ObjectDetectorOptions.builder().setMaxResults(NUM_DETECTIONS);
        objectDetector = ObjectDetector.createFromBufferAndOptions(modelBuffer, optionsBuilder.build());
        Prefs.getSharedPrefs().registerOnSharedPreferenceChangeListener(this);
        onSharedPreferenceChanged(Prefs.getSharedPrefs(),Prefs.PREF_OBJECTDETECTION_MIN_CONFIDENCE+Prefs.getModelFilename());
    }

    @Override
    public List<Recognition> recognizeImage(final Bitmap bitmap) {
        // Log this method so that it can be analyzed with systrace.
        Trace.beginSection("recognizeImage");
        List<Detection> results = objectDetector
                .detect(TensorImage.fromBitmap(bitmap));

        // Converts a list of {@link Detection} objects into a list of {@link Recognition} objects
        // to match the interface of other inference method, such as using the <a
        // href="https://github.com/tensorflow/examples/tree/master/lite/examples/object_detection/android/lib_interpreter">TFLite
        // Java API.</a>.
        final ArrayList<Recognition> recognitions = new ArrayList<>();
        int cnt = 0;
        for (Detection detection : results) {
            recognitions.add(
                    new Recognition(
                            "" + cnt++,
                            detection.getCategories().get(0).getLabel(),
                            detection.getCategories().get(0).getScore(),
                            detection.getBoundingBox()));
        }
        Trace.endSection(); // "recognizeImage"
        return recognitions;
    }

    @Override
    public int getModelInputSize() {
        return TF_OD_API_INPUT_SIZE;
    }

    @Override
    public void enableStatLogging(final boolean logStats) {
    }

    @Override
    public String getStatString() {
        return "";
    }

    @Override
    public void close() {
        if (objectDetector != null) {
            objectDetector.close();
        }
    }

    @Override
    public void setNumThreads(int numThreads) {
        if (objectDetector != null) {
            optionsBuilder.setNumThreads(numThreads);
            recreateDetector();
        }
    }

    @Override
    public void setUseNNAPI(boolean isChecked) {
        throw new UnsupportedOperationException(
                "Manipulating the hardware accelerators is not allowed in the Task"
                        + " library currently. Only CPU is allowed.");
    }

    private void recreateDetector() {
        objectDetector.close();
        objectDetector = ObjectDetector.createFromBufferAndOptions(modelBuffer,
                optionsBuilder.build());
    }

    public static MappedByteBuffer loadMappedFile(String filePath) throws IOException {
        MappedByteBuffer var9;
        try {

            FileInputStream inputStream = new FileInputStream(filePath);

            try {
                FileChannel fileChannel = inputStream.getChannel();
                var9 = fileChannel.map(FileChannel.MapMode.READ_ONLY, 0, inputStream.available());
            } catch (Throwable var12) {
                try {
                    inputStream.close();
                } catch (Throwable var11) {
                    var12.addSuppressed(var11);
                }

                throw var12;
            }

            inputStream.close();
        } catch (IOException ioException) {
            throw ioException;
        }

        return var9;
    }

    @Override
    public float getObjThresh() {
        return objThresh;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, @Nullable String key) {
        if (key == null) {
            return;
        }
        if (key.equals(Prefs.PREF_OBJECTDETECTION_MIN_CONFIDENCE + Prefs.getModelFilename())) {
            objThresh = sharedPreferences.getFloat(key, DEFAULT_CONFIDENCE);
        }
    }
}
