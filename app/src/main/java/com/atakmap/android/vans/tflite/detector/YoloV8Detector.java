package com.atakmap.android.vans.tflite.detector;

import android.graphics.Bitmap;

import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.TFLiteException;
import com.atakmap.android.vans.tflite.model.TFLiteModel;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.gpu.CompatibilityList;
import org.tensorflow.lite.gpu.GpuDelegate;
import org.tensorflow.lite.gpu.GpuDelegateFactory;
import org.tensorflow.lite.support.metadata.MetadataExtractor;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public class YoloV8Detector extends YoloDetector{

    private final static String TAG = "YoloV8Detector";

    public static Detector create(TFLiteModel model) throws TFLiteException {
        YoloV8Detector detector = new YoloV8Detector();
        detector.labels = model.labelVector;
        detector.model = model;
        detector.setup();
        return detector;
    }

    private YoloV8Detector() {
        Prefs.getSharedPrefs().registerOnSharedPreferenceChangeListener(this);
        onSharedPreferenceChanged(Prefs.getSharedPrefs(),
                Prefs.PREF_OBJECTDETECTION_MIN_CONFIDENCE + Prefs.getModelFilename());
    }

    private void setup() {
        if (interpreter != null)
            close();

        Interpreter.Options options = createDetectorOptions();
        //Initialization
        interpreter = new Interpreter(model.byteBuffer, options);
        setUpInputDimensions(model.metaExtractor);
        setUpOutputElements(model.metaExtractor);

    }

    @Override
    protected Interpreter.Options createDetectorOptions() {
        boolean isGPU = Prefs.getSharedPrefs().getString(Prefs.PREF_OBJECTDETECTION_PROCESSOR,
                Prefs.DEFAULT_OBJECTDETECTION_PROCESSOR).equals("GPU");
        int numThreads = Runtime.getRuntime().availableProcessors();
        Interpreter.Options options = new Interpreter.Options();
        CompatibilityList compList = new CompatibilityList();
        if (isGPU && compList.isDelegateSupportedOnThisDevice()) {
            GpuDelegateFactory.Options delegateOptions = compList.getBestOptionsForThisDevice();
            options.addDelegate(new GpuDelegate(delegateOptions));
        }
        options.setNumThreads(numThreads);
        return options;
    }

    @Override
    protected void setUpInputDimensions(MetadataExtractor metadataExtractor) {
        int[] inputShape = metadataExtractor.getInputTensorShape(0);
        inputWidth = inputShape[1];
        inputHeight = inputShape[2];
        // If in case input shape is in format of [1, 3, ..., ...]
        if (inputShape[1] == 3) {
            inputWidth = inputShape[2];
            inputHeight = inputShape[3];
        }
    }

    @Override
    protected void setUpOutputElements(MetadataExtractor metadataExtractor) {
        int[] outputShape = interpreter.getOutputTensor(0).shape();
        numChannels = outputShape[1];
        numElements = outputShape[2];
    }

    public List<BoundingBox> detect(Bitmap frame) {

        //Preprocess
        ByteBuffer imageBuffer = setUpInput(frame);
        TensorBuffer output = (TensorBuffer) setUpOutput();

        //run inference
        interpreter.run(imageBuffer, output.getBuffer());

        //post process
        return processOutputData(frame, output.getFloatArray());
    }

    @Override
    protected ByteBuffer setUpInput(Bitmap frame) {
        return super.setUpInput(frame);
    }

    @Override
    protected Object setUpOutput() {
        int[] shape = new int[]{1, numChannels, numElements};
        return TensorBuffer.createFixedSize(shape, interpreter.getOutputTensor(0).dataType());
    }

    @Override
    protected List<BoundingBox> processOutputData(Bitmap frame, Object output) {
        float[] array = (float[]) output;
        List<BoundingBox> boundingBoxes = new ArrayList<>();
        for (int c = 0; c < numElements; c++) {
            float maxConf = confidenceThreshold;
            int maxIdx = -1;
            int j = 4;
            int arrayIdx = c + numElements * j;
            while (j < numChannels) {
                if (array[arrayIdx] > maxConf) {
                    maxConf = array[arrayIdx];
                    maxIdx = j - 4;
                }
                j++;
                arrayIdx += numElements;
            }

            if (maxConf > confidenceThreshold) {
                String clsName = labels.get(maxIdx);
                float cx = array[c];
                float cy = array[c + numElements];
                float w = array[c + numElements * 2];
                float h = array[c + numElements * 3];
                float x1 = cx - (w / 2f);
                float y1 = cy - (h / 2f);
                float x2 = cx + (w / 2f);
                float y2 = cy + (h / 2f);
                if (x1 < 0f || x1 > 1f)
                    continue;
                if (y1 < 0f || y1 > 1f)
                    continue;
                if (x2 < 0f || x2 > 1f)
                    continue;
                if (y2 < 0f || y2 > 1f)
                    continue;
                boundingBoxes.add(new BoundingBox(x1, y1, x2, y2, w, h, maxConf, maxIdx, clsName));
            }
        }
        return boundingBoxes;
    }
}
