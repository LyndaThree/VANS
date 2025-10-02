package com.atakmap.android.vans.tflite.model;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;

import com.atakmap.android.vans.tflite.TFLiteException;
import com.atakmap.android.vans.tflite.TFLiteUtil;
import com.atakmap.android.vans.util.Toaster;
import com.atakmap.coremap.filesystem.FileSystemUtils;
import com.atakmap.coremap.log.Log;

import org.tensorflow.lite.support.metadata.MetadataExtractor;
import org.tensorflow.lite.support.metadata.schema.AssociatedFile;
import org.tensorflow.lite.support.metadata.schema.AssociatedFileType;
import org.tensorflow.lite.support.metadata.schema.TensorMetadata;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

public class TFLiteModel {
    private static final String TAG = TFLiteUtil.TAG_PREFIX + "TFLiteModel";

    public final TFLiteConfig config;
    public final MappedByteBuffer byteBuffer;
    public final MetadataExtractor metaExtractor;
    public Vector<String> labelVector;

    public TFLiteModel(AssetManager assets, String modelFilename) throws IOException, TFLiteException {
        this.config = TFLiteUtil.readConfig(assets, modelFilename);
        this.byteBuffer = loadModelBuffer(assets, modelFilename);

        try {
            this.metaExtractor = new MetadataExtractor(this.byteBuffer);
        } catch (Throwable e) {
            throw new TFLiteException("Invalid TFLite file", e);
        }

        String labelFilename = FileSystemUtils.stripExtension(modelFilename) + "." + TFLiteUtil.EXT_TXT;
        try {
            this.labelVector = loadLabelVector(assets, labelFilename, this.metaExtractor);
        } catch (IOException | TFLiteException e) {
            Log.e(TAG, "Failed to load labels for " + modelFilename, e);
            this.labelVector = null;
        }
    }

    private static MappedByteBuffer loadModelBuffer(AssetManager assets, String modelFilename) throws IOException {
        FileInputStream inputStream;
        long pos, size;

        if (TFLiteUtil.sdFile(modelFilename).exists()) {
            inputStream = new FileInputStream(TFLiteUtil.sdFile(modelFilename));
            pos = 0;
            size = inputStream.available();
        } else {
            AssetFileDescriptor fileDescriptor = assets.openFd(TFLiteUtil.assetFilename(modelFilename));
            inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
            pos = fileDescriptor.getStartOffset();
            size = fileDescriptor.getDeclaredLength();
        }

        MappedByteBuffer buffer = inputStream.getChannel().map(FileChannel.MapMode.READ_ONLY, pos, size);

        inputStream.close();

        return buffer;
    }

    private static Vector<String> loadLabelVector(AssetManager assets, String labelFilename, MetadataExtractor metadataExtractor) throws IOException, TFLiteException {
        if (!TFLiteUtil.assetOrFileExists(assets, labelFilename)) { // embedded labels
            try {
                return getEmbeddedLabels(metadataExtractor);
            } catch (Throwable e) {
                throw new TFLiteException("Failed to extract labels", e);
            }
        } else { // label file
            return getLabelsFromFile(assets, labelFilename);
        }
    }

    private static Vector<String> getEmbeddedLabels(MetadataExtractor metadataExtractor) throws IOException {
        Vector<String> labelVector = new Vector<>();
        for (int i = 0; i < metadataExtractor.getOutputTensorCount(); i++) {
            TensorMetadata metadata = metadataExtractor.getOutputTensorMetadata(i);
            for (int j = 0; j < metadata.associatedFilesLength(); j++) {
                AssociatedFile file = metadata.associatedFiles(j);
                if (file.type() == AssociatedFileType.TENSOR_AXIS_LABELS || file.type() == AssociatedFileType.TENSOR_VALUE_LABELS) {
                    InputStream inputStream = metadataExtractor.getAssociatedFile(file.name());
                    try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream))) {
                        String line;
                        while ((line = bufferedReader.readLine()) != null) {
                            labelVector.add(line);
                        }
                    }
                    final String ULTRALYTICS_TEMP_META_FILE = "temp_meta.txt";
                    if (file.name().equals(ULTRALYTICS_TEMP_META_FILE)) {
                        //This is the Ultralytics meta info found in some yolo models
                        labelVector = parseLabelsFromJavascript(labelVector.get(0));
                    }
                }
            }
        }
        return labelVector;
    }

    private static Vector<String> getLabelsFromFile(AssetManager assets, String labelFilename) throws IOException {
        Vector<String> labelVector = new Vector<>();
        File labelFile = TFLiteUtil.sdFile(labelFilename);
        InputStream labelsInputStream;
        if (labelFile.exists()) {
            labelsInputStream = new FileInputStream(labelFile);
        } else {
            labelsInputStream = assets.open(TFLiteUtil.assetFilename(labelFilename));
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(labelsInputStream))) {
            String line;
            while ((line = br.readLine()) != null) {
                labelVector.add(line);
            }
        }
        return labelVector;
    }

    //Helper function for detection filtering
    //Some models have "???" like 100 times in their label vector
    //Don't want to mess with loading the label vector process so
    //this list is created and mutated.
    public List<String> getLabelArray(){
        ArrayList<String> labelList = new ArrayList<>();
        for(String s : labelVector){
            if(!labelList.contains(s))
                labelList.add(s);
        }
        return labelList;
    }

    public static Vector<String> parseLabelsFromJavascript(String meta) throws TFLiteException{
        String search = "'names': {";
        int splitMeta = meta.indexOf(search);
        int splitMetaEnd = meta.indexOf("}",splitMeta);
        if(splitMeta == -1 || splitMetaEnd == -1){
            throw new TFLiteException("Error Parsing Labels");
        }
        String labels = meta.substring(splitMeta + search.length(),splitMetaEnd);
        String[] labelArray = labels.split(",");
        Vector<String> labelVector = new Vector<>();
        for(String label : labelArray){
            try{
                String s = label.split(": '")[1].replace("'","").trim();
                labelVector.add(s);
            } catch (ArrayIndexOutOfBoundsException e){
                Toaster.show("Error Parsing Labels");
                throw new TFLiteException("Error Parsing Labels");
            }
        }
        return labelVector;
    }
}