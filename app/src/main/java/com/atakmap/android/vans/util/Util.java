package com.atakmap.android.vans.util;

import android.text.format.DateFormat;

import com.atakmap.android.maps.MapView;
import com.atakmap.android.vans.tflite.model.TFLiteModel;
import com.atakmap.coremap.log.Log;

import org.tensorflow.lite.support.metadata.MetadataExtractor;
import org.tensorflow.lite.support.metadata.schema.AssociatedFile;
import org.tensorflow.lite.support.metadata.schema.ModelMetadata;
import org.tensorflow.lite.support.metadata.schema.TensorMetadata;

import java.util.Arrays;
import java.util.Date;

public class Util {
    public static final String TAG_PREFIX = "VANS/", TAG = TAG_PREFIX + "Util";

    public static String[] joinStringArrays(String[] arr1, String[] arr2) {
        if(arr1 == null && arr2 == null)
            return new String[0];
        if(arr1 == null)
            return arr2;
        if(arr2 == null)
            return arr1;
        String[] ret = new String[arr1.length + arr2.length];
        System.arraycopy(arr1, 0, ret, 0, arr1.length);
        System.arraycopy(arr2, 0, ret, arr1.length, arr2.length);
        return ret;
    }

    public static boolean anyAreNaN(Double... darr) {
        for (Double d : darr) {
            if (Double.isNaN(d))
                return true;
        }
        return false;
    }

    public static String getDateTime() {
        Date now = new Date();
        DateFormat.format("yyyy-MM-dd_hh:mm:ss", now);

        return now.toString();
    }

    public static String atakCallsign() {
        return MapView.getMapView().getDeviceCallsign();
    }

    interface ParamCallback<T> {
        void call(T t);
    }

    public static void logModelMetadata(TFLiteModel model) {
        try {
            MetadataExtractor meta = model.metaExtractor;
            Log.d(TAG, "=== modelMetadata ===");
            if (meta.hasMetadata()) {
                ModelMetadata metadata = meta.getModelMetadata();
                Log.d(TAG, "\tname : " + metadata.name());
                Log.d(TAG, "\tauthor : " + metadata.author());
                Log.d(TAG, "\tdescription : " + metadata.description());
                Log.d(TAG, "\tversion : " + metadata.version());
                Log.d(TAG, "\tlicense : " + metadata.license());
                for (String fileName : meta.getAssociatedFileNames()) {
                    Log.d(TAG, "\tassociatedFile: " + fileName);
                }

                for (int i = 0; i < meta.getInputTensorCount(); ++i) {
                    Log.d(TAG, "\t== input tensor ==");
                    TensorMetadata tensorMetadata = meta.getInputTensorMetadata(i);
                    if (tensorMetadata != null) {
                        Log.d(TAG, "\t\tname: " + tensorMetadata.description());
                        Log.d(TAG, "\t\tdescription: " + tensorMetadata.description());
                        if (tensorMetadata.stats() != null) {
                            for (int m = 0; m < tensorMetadata.stats().minLength(); ++m) {
                                Log.d(TAG, "\t\tstats.min[" + m + "]: " + tensorMetadata.stats().min(m));
                            }
                            for (int m = 0; m < tensorMetadata.stats().maxLength(); ++m) {
                                Log.d(TAG, "\t\tstats.max[" + m + "]: " + tensorMetadata.stats().max(m));
                            }
                        }
                        for (int d = 0; d < tensorMetadata.dimensionNamesLength(); ++d) {
                            Log.d(TAG, "\t\tdimensionNames[" + d + "]: " + tensorMetadata.dimensionNames(d));
                        }
                        for (int f = 0; f < tensorMetadata.associatedFilesLength(); ++f) {
                            AssociatedFile file = tensorMetadata.associatedFiles(f);
                            Log.d(TAG, "\t\tassociatedFile.name: " + file.name());
                            Log.d(TAG, "\t\tassociatedFile.type: " + file.type());
                            Log.d(TAG, "\t\tassociatedFile.description: " + file.description());
                        }
                    }

                    Log.d(TAG, "\t\tshape: " + Arrays.toString(meta.getInputTensorShape(i)));
                    Log.d(TAG, "\t\ttype: " + String.valueOf(meta.getInputTensorType(i)));

                    MetadataExtractor.QuantizationParams quantization = meta.getInputTensorQuantizationParams(i);
                    Log.d(TAG, "\t\tquantization: scale=" + quantization.getScale() + ", zeroPoint=" + quantization.getZeroPoint());
                }

                for (int i = 0; i < meta.getOutputTensorCount(); ++i) {
                    Log.d(TAG, "\t== output tensor ==");
                    TensorMetadata tensorMetadata = meta.getOutputTensorMetadata(i);
                    if (tensorMetadata != null) {
                        Log.d(TAG, "\t\tname: " + tensorMetadata.description());
                        Log.d(TAG, "\t\tdescription: " + tensorMetadata.description());
                        if (tensorMetadata.stats() != null) {
                            for (int m = 0; m < tensorMetadata.stats().minLength(); ++m) {
                                Log.d(TAG, "\t\tstats.min[" + m + "]: " + tensorMetadata.stats().min(m));
                            }
                            for (int m = 0; m < tensorMetadata.stats().maxLength(); ++m) {
                                Log.d(TAG, "\t\tstats.max[" + m + "]: " + tensorMetadata.stats().max(m));
                            }
                        }
                        for (int d = 0; d < tensorMetadata.dimensionNamesLength(); ++d) {
                            Log.d(TAG, "\t\tdimensionNames[" + d + "]: " + tensorMetadata.dimensionNames(d));
                        }
                        for (int f = 0; f < tensorMetadata.associatedFilesLength(); ++f) {
                            AssociatedFile file = tensorMetadata.associatedFiles(f);
                            Log.d(TAG, "\t\tassociatedFile.name: " + file.name());
                            Log.d(TAG, "\t\tassociatedFile.type: " + file.type());
                            Log.d(TAG, "\t\tassociatedFile.description: " + file.description());
                        }
                    }

                    Log.d(TAG, "\t\tshape: " + Arrays.toString(meta.getOutputTensorShape(i)));
                    Log.d(TAG, "\t\ttype: " + String.valueOf(meta.getOutputTensorType(i)));

                    MetadataExtractor.QuantizationParams quantization = meta.getOutputTensorQuantizationParams(i);
                    Log.d(TAG, "\t\tquantization: scale=" + quantization.getScale() + ", zeroPoint=" + quantization.getZeroPoint());
                }
            } else {
                Log.d(TAG, "\tno data");
            }
            Log.d(TAG, "=== end ===");
        } catch (Throwable e) {
            Log.e(TAG, "Metadata error: ", e);
        }
    }
}