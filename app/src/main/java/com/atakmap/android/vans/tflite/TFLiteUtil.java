package com.atakmap.android.vans.tflite;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.AssetManager;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.atakmap.android.gui.ImportFileBrowserDialog;
import com.atakmap.android.vans.VANSPlugin;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.tflite.detector.TFLiteDetector;
import com.atakmap.android.vans.tflite.detector.YoloV4Detector;
import com.atakmap.android.vans.tflite.detector.YoloV5Detector;
import com.atakmap.android.vans.tflite.detector.YoloV8Detector;
import com.atakmap.android.vans.tflite.dialog.ConfigEditDialog;
import com.atakmap.android.vans.tflite.dialog.ModelImportDialog;
import com.atakmap.android.vans.tflite.model.TFLiteConfig;
import com.atakmap.android.vans.tflite.model.TFLiteModel;
import com.atakmap.android.vans.util.Toaster;
import com.atakmap.coremap.filesystem.FileSystemUtils;
import com.atakmap.coremap.log.Log;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class TFLiteUtil {
    public static final String TAG_PREFIX = "TFLITE/";
    private static final String TAG = TAG_PREFIX + "FileUtil";

    interface ModelSelectListener {
        void onModelSelect(String modelFilename);
    }

    public interface ImportCompleteListener {
        void onImportComplete();
    }

    public static final Gson GSON = new GsonBuilder().create();

    private static final File tfliteDir = new File(FileSystemUtils.getItem(FileSystemUtils.TOOL_DATA_DIRECTORY), "tflite");
    public static final String
            EXT_TXT = "txt",
            EXT_TFLITE = "tflite",
            EXT_TFCONFIG = "tfconfig";

    private static String ext(String extension) {
        return "." + extension;
    }

    public static String shortSDPath(File f) {
        return f.getPath().replaceAll("^/storage/emulated/0/", "");
    }

    public static String getConfigFilename(String modelFilename) {
        return FileSystemUtils.stripExtension(modelFilename) + ext(EXT_TFCONFIG);
    }

    public static File sdFile(String fileName) {
        return new File(tfliteDir, fileName);
    }

    public static String assetFilename(String modelFilename) {
        return EXT_TFLITE + "/" + modelFilename;
    }

    public static boolean assetExists(AssetManager assets, String fileName) {
        try (InputStream ignored = assets.open(assetFilename(fileName))) {
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    public static boolean assetOrFileExists(AssetManager assets, String fileName) {
        return sdFile(fileName).exists() || assetExists(assets, fileName);
    }

    private static void checkToResetCurrentModel(String changedModelFilename, boolean restartIfRunning) {
        String currentModelFilename = Prefs.getModelFilename();
        if (currentModelFilename.equals(changedModelFilename)) {
            if (!sdFile(currentModelFilename).exists()) {
                Prefs.setEnabled(false);
                Prefs.resetModelFilename();
                Toaster.show("Current model reset to default, detection stopped");
                return;
            }
            if (restartIfRunning) {
                ObjectDetectionManager.getInstance().restartDetection();
            } else {
                Prefs.setEnabled(false);
                Toaster.show("Detection stopped due to model change");
            }
        }
    }

    public static String[] getAllModelNames(Context pluginCtx) {
        // get models from assets
        List<String> models = new ArrayList<>();
        try {
            String[] tfliteAssets = pluginCtx.getAssets().list("tflite");
            if (tfliteAssets != null) {
                for (String assetName : tfliteAssets) {
                    if (assetName.endsWith(ext(EXT_TFLITE))) {
                        models.add(assetName);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to get asset list", e);
        }

        Collections.sort(models);

        models.addAll(Arrays.asList(getFileModelNames()));

        return models.toArray(new String[0]);
    }

    public static String[] getFileModelNames() {
        // get models from sd card
        List<String> fileModels = new ArrayList<>();
        try {
            String[] tfliteFiles = tfliteDir.list(new FilenameFilter() {
                @Override
                public boolean accept(File dir, String name) {
                    return name.endsWith(ext(EXT_TFLITE));
                }
            });
            if (tfliteFiles != null) {
                fileModels.addAll(Arrays.asList(tfliteFiles));
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Failed to get file list", e);
        }

        Collections.sort(fileModels);

        return fileModels.toArray(new String[0]);
    }

    private static AlertDialog modelChoiceDialogWithCallback(Context dialogCtx,
                                                             String title, String[] modelFileNames,
                                                             @NonNull ModelSelectListener selectListener) {
        int currentIndex = Arrays.asList(modelFileNames)
                .indexOf(Prefs.getString(Prefs.OBJECT_DETECTION_MODEL_FILENAME));

        return new AlertDialog.Builder(dialogCtx)
                .setTitle(title)
                .setSingleChoiceItems(modelFileNames, currentIndex,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int i) {
                                selectListener.onModelSelect(modelFileNames[i]);
                                dialog.dismiss();
                            }
                        })
                .setNeutralButton("Cancel", null)
                .create();
    }

    public static void showModelSelectDialog(Context pluginCtx, Context dialogCtx) {
        modelChoiceDialogWithCallback(dialogCtx,
                "Select Object Detection Model",
                getAllModelNames(pluginCtx),
                new ModelSelectListener() {
                    @Override
                    public void onModelSelect(String modelFilename) {
                        if (assetOrFileExists(pluginCtx.getAssets(), getConfigFilename(modelFilename))) {
                            Prefs.edit()
                                    .putString(Prefs.OBJECT_DETECTION_MODEL_FILENAME, modelFilename)
                                    .apply();
                        } else {
                            showMissingConfigPrompt(pluginCtx, dialogCtx, modelFilename, new ConfigEditDialog.ConfigEditCallback() {
                                @Override
                                public void editFinalized(TFLiteConfig config) {
                                    Prefs.edit()
                                            .putString(Prefs.OBJECT_DETECTION_MODEL_FILENAME, modelFilename)
                                            .apply();
                                }
                            });
                        }
                    }
                })
                .show();
    }

    public static void showModelDeleteDialog(Context dialogCtx) {
        modelChoiceDialogWithCallback(dialogCtx,
                "Delete Object Detection Model",
                getFileModelNames(),
                new ModelSelectListener() {
                    @Override
                    public void onModelSelect(String modelFilename) {
                        new AlertDialog.Builder(dialogCtx)
                                .setTitle("Delete Model?")
                                .setMessage("Confirm deletion of model: \n    " + modelFilename)
                                .setPositiveButton("Delete Model", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialogInterface, int i) {
                                        try {
                                            deleteModel(modelFilename);
                                            deleteConfig(modelFilename);
                                            Toaster.show("Model deleted");
                                            checkToResetCurrentModel(modelFilename, false);
                                        } catch (SecurityException e) {
                                            Toaster.show("Delete failed: access denied");
                                        }
                                    }
                                })
                                .setNeutralButton("Only Delete Model Config", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        try {
                                            deleteConfig(modelFilename);
                                            Toaster.show("Model config deleted");
                                            checkToResetCurrentModel(modelFilename, false);
                                        } catch (SecurityException e) {
                                            Toaster.show("Delete failed: access denied");
                                        }
                                    }
                                })
                                .setNegativeButton("Cancel", null)
                                .create()
                                .show();
                    }
                })
                .show();
    }

    public static void showModelImportDialog(Context pluginCtx, Context dialogCtx) {
        showModelImportDialog(pluginCtx, dialogCtx, null);
    }

    public static void showModelImportDialog(Context pluginCtx, Context dialogCtx, ImportCompleteListener completeListener) {
        ImportFileBrowserDialog.show(
                "Select a TFLite Model File",
                new String[]{ TFLiteUtil.EXT_TFLITE },
                new ImportFileBrowserDialog.DialogDismissed() {
                    @Override public void onDialogClosed() {}

                    @Override
                    public void onFileSelected(File modelFile) {
                        new ModelImportDialog(pluginCtx, dialogCtx, modelFile, new ModelImportDialog.ModelImportCallback() {
                            @Override
                            public void importFinalized(File modelSrc, File labelSrc) {
                                importModel(pluginCtx, dialogCtx, modelSrc, labelSrc);
                                if (completeListener != null)
                                    completeListener.onImportComplete();
                            }
                        }).show();
                    }
                }, dialogCtx);
    }

    public static void showMissingConfigPrompt(Context pluginCtx, Context dialogCtx, String modelFilename, @Nullable ConfigEditDialog.ConfigEditCallback editCallback) {
        new AlertDialog.Builder(dialogCtx)
                .setTitle("Create Model Config?")
                .setMessage("No configuration exists for this model. Create one?")
                .setPositiveButton("Create Config", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        showConfigEditDialog(pluginCtx, dialogCtx, modelFilename, editCallback);
                    }
                })
                .setNegativeButton("Cancel", null)
                .create()
                .show();
    }

    public static void showConfigEditDialog(Context pluginCtx, Context dialogCtx, String modelFilename, @Nullable ConfigEditDialog.ConfigEditCallback editCallback) {
        String modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot create config, invalid model filename");
            return;
        }

        TFLiteConfig config = null;
        try {
            config = readConfig(null, modelFilename);
        } catch (IOException | JsonSyntaxException ignored) {}

        if (config == null) {
            config = getConfigFromFilename(modelFilename);
        }

        new ConfigEditDialog(pluginCtx, dialogCtx, config, new ConfigEditDialog.ConfigEditCallback() {
            @Override
            public void editFinalized(TFLiteConfig config) {
                try {
                    if (tfliteDir.exists() || tfliteDir.mkdirs()) {

                        writeConfig(modelFilename, config);

                        checkToResetCurrentModel(modelFilename, true);

                        if (editCallback != null)
                            editCallback.editFinalized(config);
                        return;
                    }
                } catch (IOException e) {
                    Log.e(TAG, "Failed to write config", e);
                }
                Toaster.show("Config write failed");
                checkToResetCurrentModel(modelFilename, false);
            }
        }).show();
    }

    private static void importModel(Context pluginCtx, Context dialogCtx, File modelSrc, File labelSrc) {
        String modelFilename = modelSrc.getName(),
               modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot import model, invalid model filename");
            return;
        }

        File modelDest = sdFile(modelName + ext(EXT_TFLITE)),
             labelDest = labelSrc == null ? null : sdFile(modelName + ext(EXT_TXT)),
             configSrc = new File(modelSrc.getParent(), modelName + ext(EXT_TFCONFIG)),
             configDest = sdFile(modelName + ext(EXT_TFCONFIG));

        Log.d(TAG, ""+configSrc +"\n" + configDest);

        if (modelDest.exists()) {
            deleteModel(modelFilename);
            deleteConfig(modelFilename);
        }

        try {
            if (tfliteDir.exists() || tfliteDir.mkdirs()) {
                FileSystemUtils.copyFile(modelSrc, modelDest);
                if (labelDest != null) {
                    FileSystemUtils.copyFile(labelSrc, labelDest);
                }
                if (configSrc.exists()) {
                    FileSystemUtils.copyFile(configSrc, configDest);
                } else {
                    showMissingConfigPrompt(pluginCtx, dialogCtx, modelFilename, null);
                }

                Toaster.show("Import successful");
                checkToResetCurrentModel(modelFilename, true);
                return;
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to copy model", e);
        }
        Toaster.show("Import failed");
        checkToResetCurrentModel(modelFilename, false);
    }

    private static void deleteModel(@NonNull String modelFilename) throws SecurityException {
        String modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot delete model, empty file name");
            return;
        }

        sdFile(modelName + ext(EXT_TFLITE)).delete();
        sdFile(modelName + ext(EXT_TXT)).delete();
    }

    public static TFLiteConfig readConfig(AssetManager assets, @NonNull String modelFilename) throws IOException, JsonSyntaxException {
        String modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot read config, empty file name");
            return null;
        }

        String configStr;

        String configFilename = modelName + ext(EXT_TFCONFIG);
        File configFile = sdFile(configFilename);
        if (configFile.exists()) {
            configStr = FileSystemUtils.copyStreamToString(configFile);
        } else if (assets != null) {
            configStr = FileSystemUtils.copyStreamToString(
                    assets.open(assetFilename(configFilename)),
                    true, StandardCharsets.UTF_8);
        } else {
            return null;
        }

        return GSON.fromJson(configStr, TFLiteConfig.class);
    }

    private static TFLiteConfig getConfigFromFilename(String modelFilename) {
        TFLiteConfig config = new TFLiteConfig();

        // in theory this needs to be more general
        String modelName = FileSystemUtils.stripExtension(modelFilename).toLowerCase();

        TFLiteConfig.Algorithm algorithm = TFLiteConfig.Algorithm.SSD;
        int version = TFLiteConfig.Algorithm.YOLO.min;
        if (modelName.contains("yolo")) {
            algorithm = TFLiteConfig.Algorithm.YOLO;

            if (modelName.contains("yolov5")) {
                version = 5;
            }
        }

        config.algorithm = algorithm.name() + (algorithm.handleVersions ? "v" + version : "");

        if (modelName.contains("tiny")) {
            config.isTiny = true;
        }

        if (modelName.contains("quantized")) {
            config.isQuantized = true;
        }

        return config;
    }

    private static void writeConfig(@NonNull String modelFilename, TFLiteConfig config) throws IOException {
        String modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot write config, empty file name");
            return;
        }

        File configFile = new File(tfliteDir, modelName + ext(EXT_TFCONFIG));
        FileSystemUtils.write(new FileOutputStream(configFile), GSON.toJson(config)); // this method closes the outstream
    }

    private static void deleteConfig(@NonNull String modelFilename) throws SecurityException {
        String modelName = FileSystemUtils.stripExtension(modelFilename);
        if (TextUtils.isEmpty(modelName)) {
            Toaster.show("Cannot delete config, empty file name");
            return;
        }

        sdFile(modelName + ext(EXT_TFCONFIG)).delete();
    }

    public static Detector getDetector(String modelFilename, Context pluginCtx) throws IOException {
        Detector detector = null;
        TFLiteModel model = new TFLiteModel(pluginCtx.getAssets(), modelFilename);
        String[] parts = model.config.algorithm.split("v");
        TFLiteConfig.Algorithm algorithm = TFLiteConfig.Algorithm.valueOf(parts[0].trim());
        int version = 0;
        if (parts.length > 1)
            version = Integer.parseInt(parts[1]);

        switch (algorithm) {
            case SSD: {
                detector = TFLiteDetector.create(model);
                break;
            }
            case YOLO: {
                switch (version) {
                    case 4: {
                        detector = YoloV4Detector.create(model);
                        break;
                    }
                    case 5: {
                        detector = YoloV5Detector.create(model);
                        break;
                    }
                    case 8: {
                        detector = YoloV8Detector.create(model);
                        break;
                    }
                    default:
                        throw new TFLiteException(algorithm.name() + " v" + version + " is not supported");
                }
            }
        }
        return detector;
    }
}