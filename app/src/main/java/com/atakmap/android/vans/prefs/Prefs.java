package com.atakmap.android.vans.prefs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceManager;
import android.text.Editable;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Toast;

import com.atakmap.android.maps.MapView;
import com.atakmap.android.util.AfterTextChangedWatcher;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.tflite.ObjectDetectionManager;
import com.atakmap.android.vans.tflite.TFLiteUtil;
import com.atakmap.android.vans.tflite.detector.Detector;
import com.atakmap.android.vans.tflite.model.TFLiteModel;
import com.atakmap.android.vans.util.Toaster;
import com.atakmap.app.preferences.ToolsPreferenceFragment;
import com.atakmap.coremap.filesystem.FileSystemUtils;

import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class Prefs implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String
            FULL_PACKAGE = "com.atakmap.android.vans",
            PREFS_KEY = FULL_PACKAGE + ".preferences";

    public static final String
            OBJECT_DETECTION_ENABLED = PREFS_KEY + ".object_detection_enabled",
            OBJECT_DETECTION_INTERVAL = PREFS_KEY + ".object_detection_interval",
            OBJECT_DETECTION_MAX_ERROR_STREAK = PREFS_KEY + ".object_detection_max_error_streak",
            OBJECT_DETECTION_MODEL_FILENAME = PREFS_KEY + ".object_detection_config_filename",
            OBJECT_DETECTION_MAPSHOT_ENABLED = PREFS_KEY + ".object_detection_mapshot_enabled",
            OBJECT_DETECTION_MAPSHOT_BROADCAST = PREFS_KEY + ".object_detection_mapshot_broadcast",
            PREF_OBJECTDETECTION_CLASS_FILTER = PREFS_KEY + "class_filter",
            PREF_OBJECTDETECTION_MIN_CONFIDENCE = PREFS_KEY + "min_confidence",
            PREF_OBJECTDETECTION_PROCESSOR = PREFS_KEY + "processor",
            OBJECT_DETECTION_VIBRATE = PREFS_KEY + ".object_detection_vibrate";

    public static final Bundle Defaults = new Bundle();
    static {
        Defaults.putBoolean(OBJECT_DETECTION_ENABLED, false);
        Defaults.putString(OBJECT_DETECTION_MODEL_FILENAME, "tiny_yolo-Elements-VisDrone_w800_h800_d0_c12_train_best-fp32_embed.tflite");
        Defaults.putInt(OBJECT_DETECTION_INTERVAL, 250);
        Defaults.putInt(OBJECT_DETECTION_MAX_ERROR_STREAK, 10);
        Defaults.putBoolean(OBJECT_DETECTION_MAPSHOT_ENABLED, false);
        Defaults.putBoolean(OBJECT_DETECTION_MAPSHOT_BROADCAST, false);
        Defaults.putBoolean(OBJECT_DETECTION_VIBRATE, false);
        Defaults.putString(PREF_OBJECTDETECTION_PROCESSOR,"CPU");
    }
    public static final String DEFAULT_OBJECTDETECTION_PROCESSOR = "CPU";

    private static SharedPreferences sharedPrefs;

    public Prefs(Context activityCtx, Context pluginCtx) {
        sharedPrefs = PreferenceManager.getDefaultSharedPreferences(activityCtx);

        ToolsPreferenceFragment.register(
                new ToolsPreferenceFragment.ToolPreference(
                        "VANS Preferences", "Preferences for the VANS plugin",
                        PREFS_KEY,
                        pluginCtx.getDrawable(R.drawable.ic_launcher),
                        new PrefsFragment(pluginCtx, validationListener)
                )
        );

        sharedPrefs.registerOnSharedPreferenceChangeListener(this);
    }

    public void dispose() {
        ToolsPreferenceFragment.unregister(PREFS_KEY);
        prefChangedListeners.clear();
        sharedPrefs.unregisterOnSharedPreferenceChangeListener(this);
    }

    public static SharedPreferences.Editor edit() {
        return sharedPrefs.edit();
    }

    public static String getString(String key) {
        return sharedPrefs.getString(key, Defaults.getString(key));
    }

    public static int getInt(String key) {
        int def = Defaults.getInt(key);
        String s = sharedPrefs.getString(key, String.valueOf(def));
        try {
            return Integer.parseInt(s);
        } catch (Exception ignored) {
            return def;
        }
    }

    public static boolean getBoolean(String key) {
        return sharedPrefs.getBoolean(key, Defaults.getBoolean(key));
    }

    private final Preference.OnPreferenceChangeListener validationListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference pref, Object newVal) {
            String key = pref.getKey();
            switch (key) {
                case OBJECT_DETECTION_INTERVAL:
                case OBJECT_DETECTION_MAX_ERROR_STREAK: { // int validation
                    int curVal = getInt(key);
                    int val;
                    try {
                        val = Integer.parseInt((String) newVal);
                        if (val == curVal) return false;
                    } catch (Exception ignored) {
                        Toaster.show("Invalid integer: " + newVal, Toast.LENGTH_LONG);
                        return false;
                    }


                    if (OBJECT_DETECTION_INTERVAL.equals(key) && val < 1) {
                        Toaster.show("Value must be greater than 0", Toast.LENGTH_LONG);
                        return false;
                    }

                    if (OBJECT_DETECTION_MAX_ERROR_STREAK.equals(key) && val < 0) {
                        Toaster.show("Value must be greater than or equal to 0", Toast.LENGTH_LONG);
                        return false;
                    }

                    break;
                }
                case OBJECT_DETECTION_ENABLED:
                case OBJECT_DETECTION_MAPSHOT_ENABLED:
                case OBJECT_DETECTION_MAPSHOT_BROADCAST:
                case OBJECT_DETECTION_VIBRATE: { // boolean validation
                    if (Objects.equals(newVal, getBoolean(key))) return false;
                    break;
                }
                case OBJECT_DETECTION_MODEL_FILENAME: { // string validation
                    if (Objects.equals(newVal, getString(key))) return false;
                    break;
                }
            }
            return true;
        }
    };

    private static final Map<String, List<PrefChangedListener>> prefChangedListeners = new HashMap<>();

    public interface PrefChangedListener {
        void onPrefChanged(String prefKey, Object newVal);
    }

    @SuppressWarnings("ConstantConditions")
    public static void addPrefChangedListener(PrefChangedListener l, String... prefKeys) {
        String[] keys =
                prefKeys != null && prefKeys.length > 0 ?
                        prefKeys :
                        prefChangedListeners.keySet().toArray(new String[0]);
        for (String prefKey : keys) {
            if (!prefChangedListeners.containsKey(prefKey))
                prefChangedListeners.put(prefKey, new ArrayList<>());

            prefChangedListeners.get(prefKey).add(l);
        }
    }

    @SuppressWarnings("ConstantConditions")
    public static void removePrefChangedListener(PrefChangedListener l, String... prefKeys) {
        String[] keys =
                prefKeys != null && prefKeys.length > 0 ?
                        prefKeys :
                        prefChangedListeners.keySet().toArray(new String[0]);
        for (String prefKey : keys) {
            if (!prefChangedListeners.containsKey(prefKey)) return;
            prefChangedListeners.get(prefKey).remove(l);
        }
    }

    private void fireOnPrefChanged(String prefKey, Object newVal) {
        List<PrefChangedListener> listeners = prefChangedListeners.get(prefKey);
        if (listeners == null) return;

        for (PrefChangedListener l : listeners) {
            switch (prefKey) {
                case OBJECT_DETECTION_INTERVAL:
                case OBJECT_DETECTION_MAX_ERROR_STREAK:
                    l.onPrefChanged(prefKey, Integer.parseInt((String) newVal)); break;
                default:
                    l.onPrefChanged(prefKey, newVal);
            }
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        fireOnPrefChanged(key, prefs.getAll().get(key));
    }

    public static void setEnabled(boolean b) {
        edit().putBoolean(OBJECT_DETECTION_ENABLED, b).apply();
    }

    public static String getModelFilename() {
        return getString(OBJECT_DETECTION_MODEL_FILENAME);
    }

    public static void resetModelFilename() {
        edit().putString(OBJECT_DETECTION_MODEL_FILENAME,
                Defaults.getString(OBJECT_DETECTION_MODEL_FILENAME)).apply();
    }

    public static SharedPreferences getSharedPrefs(){
        return sharedPrefs;
    }

    public static void showClassFilterDialog(Context dialogCtx, Context pluginCtx) {
        //We assume that an empty filter class means no filter
        final AlertDialog.Builder builder = new AlertDialog.Builder(dialogCtx);
        String modelFilename = getModelFilename();

        if (!TFLiteUtil.assetOrFileExists(pluginCtx.getAssets(), modelFilename)) {
            modelFilename = Defaults.getString(OBJECT_DETECTION_MODEL_FILENAME);
        }
        try {
            TFLiteModel model = new TFLiteModel(pluginCtx.getAssets(), modelFilename);
            List<String> labelList = model.getLabelArray();
            boolean[] checkedItems = new boolean[labelList.size()];
            Set<String> filterString = new HashSet<>(
                    sharedPrefs.getStringSet(PREF_OBJECTDETECTION_CLASS_FILTER + modelFilename, new HashSet<>()));
            if (!FileSystemUtils.isEmpty(filterString)) {
                for (int i = 0; i < labelList.size(); i++) {
                    for (String s : filterString) {
                        if (labelList.get(i).equals(s)) {
                            checkedItems[i] = true;
                            break;
                        }
                    }
                }
            } else {
                //Nothing set - all should be checked
                Arrays.fill(checkedItems, true);
            }

            builder.setMultiChoiceItems(labelList.toArray(new String[0]), checkedItems, new DialogInterface.OnMultiChoiceClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                    checkedItems[which] = isChecked;
                }
            });
            String finalModelFilename = modelFilename;
            String confirmString = pluginCtx.getString(R.string.confirm);
            builder.setPositiveButton(confirmString, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    HashSet<String> stringSet = new HashSet<>();
                    for (int i = 0; i < checkedItems.length; i++) {
                        if (checkedItems[i]) {
                            stringSet.add((labelList.get(i)));
                        }
                    }
                    sharedPrefs.edit().putStringSet(PREF_OBJECTDETECTION_CLASS_FILTER + finalModelFilename,
                            stringSet).apply();
                }
            });
            String cancelString = pluginCtx.getString(R.string.cancel);
            builder.setNegativeButton(cancelString, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    dialog.cancel();
                }
            });
            builder.setNeutralButton(pluginCtx.getText(R.string.toggle_all), null);
            String titleString = pluginCtx.getString(R.string.class_filter_title);
            builder.setTitle(titleString);
            final AlertDialog ad = builder.create();
            ad.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override
                public void onShow(DialogInterface dialog) {
                    ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            boolean isChecked = !checkedItems[0];
                            for (int i = 0; i < labelList.size(); i++) {
                                ad.getListView().setItemChecked(i, isChecked);
                                checkedItems[i] = isChecked;
                            }
                        }
                    });
                }
            });
            ad.show();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static void showEditConfidenceDialog(Context dialogCtx, Context pluginCtx) {
        final AlertDialog.Builder builder = new AlertDialog.Builder(dialogCtx);
        String modelFilename = getModelFilename();
        SharedPreferences sharedPrefs = Prefs.getSharedPrefs();
        DecimalFormat df = new DecimalFormat("##.##");
        if (!TFLiteUtil.assetOrFileExists(pluginCtx.getAssets(), modelFilename)) {
            modelFilename = Defaults.getString(OBJECT_DETECTION_MODEL_FILENAME);
        }
        try {
            Detector detector = TFLiteUtil.getDetector(modelFilename, pluginCtx);
            if (detector != null) {
                float defaultConfidence = Detector.DEFAULT_CONFIDENCE;
                float confidence = sharedPrefs.getFloat(PREF_OBJECTDETECTION_MIN_CONFIDENCE + modelFilename, defaultConfidence) * 100;

                LayoutInflater inflater = LayoutInflater.from(pluginCtx);
                View view = inflater.inflate(R.layout.single_edit_seekbar_dialog, null);
                EditText editField = view.findViewById(R.id.single_seekbar_value);
                editField.setText(df.format(confidence));
                editField.setInputType(InputType.TYPE_CLASS_NUMBER);
                SeekBar seekBar = view.findViewById(R.id.single_seekbar);
                seekBar.setProgress((int) confidence);
                seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        editField.setText(String.valueOf(progress));
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {

                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {

                    }
                });

                builder.setTitle(pluginCtx.getText(R.string.min_confidence_title));
                String finalModelFilename = modelFilename;
                builder.setPositiveButton(pluginCtx.getText(R.string.confirm), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        float f = Float.parseFloat(editField.getText().toString()) / 100;
                        sharedPrefs.edit().putFloat(
                                PREF_OBJECTDETECTION_MIN_CONFIDENCE + finalModelFilename,
                                f).apply();
                    }
                });
                builder.setNegativeButton(pluginCtx.getText(R.string.cancel), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                    }
                });
                builder.setNeutralButton(pluginCtx.getText(R.string.reset_to_default), null);
                builder.setView(view);
                AlertDialog ad = builder.create();
                ad.setOnShowListener(new DialogInterface.OnShowListener() {
                    @Override
                    public void onShow(DialogInterface dialog) {
                        ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_NEUTRAL)
                                .setOnClickListener(new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        seekBar.setProgress((int) (defaultConfidence * 100));
                                    }
                                });
                    }
                });

                ad.show();
                Button positiveButton = ad.getButton(DialogInterface.BUTTON_POSITIVE);
                editField.addTextChangedListener(new AfterTextChangedWatcher() {
                    @Override
                    public void afterTextChanged(Editable editable) {
                        if (editable.length() != 0) {
                            try {
                                float parsedFloat = Float.parseFloat(editable.toString());
                                if (parsedFloat < 0 || parsedFloat > 100) {
                                    toast("Must should be between 0 - 100%");
                                    positiveButton.setEnabled(false);
                                } else
                                    positiveButton.setEnabled(true);
                            } catch (NumberFormatException nfe) {
                                toast("Must be within range 0 - 100%");
                                positiveButton.setEnabled(false);
                            }
                        } else {
                            positiveButton.setEnabled(false);
                        }
                    }
                });
            } else {
                toast("Error loading Object Detector");
            }
        } catch (IOException e) {
            toast("Error loading Object Detector");
        }
    }

    public static void showProcessorSelectDialog(Context dialogCtx, Context pluginCtx) {
        String[] processorNames = {"CPU", "GPU"};
        String title = "Select Processor";
        String currentProcessor = Prefs.getSharedPrefs().getString(
                Prefs.PREF_OBJECTDETECTION_PROCESSOR, Prefs.DEFAULT_OBJECTDETECTION_PROCESSOR);
        int currentIndex = Arrays.asList(processorNames).indexOf(currentProcessor);
        AlertDialog.Builder dialog = new AlertDialog.Builder(dialogCtx);
                dialog.setTitle(title)
                .setSingleChoiceItems(processorNames, currentIndex,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int i) {
                                if(i != currentIndex) {
                                    Prefs.getSharedPrefs().edit()
                                            .putString(Prefs.PREF_OBJECTDETECTION_PROCESSOR, processorNames[i])
                                            .apply();
                                    if(processorNames[i].equals("GPU")) {
                                        showGPUWarningDialog(pluginCtx);
                                    } else {
                                        ObjectDetectionManager.getInstance().restartDetection();
                                    }

                                }
                                dialog.dismiss();
                            }
                        })
                .setNeutralButton("Cancel", null)
                .create();
        dialog.show();
    }

    private static void showGPUWarningDialog(Context pluginCtx){
        AlertDialog.Builder builder = new AlertDialog.Builder(MapView.getMapView().getContext());
        String title = pluginCtx.getString(R.string.gpu_warning_title);
        String message = pluginCtx.getString(R.string.gpu_warning_message);
        String yes = pluginCtx.getString(R.string.yes);
        String no = pluginCtx.getString(R.string.no);
        builder.setTitle(title);
        builder.setMessage(message);
        builder.setPositiveButton(yes, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                ObjectDetectionManager.getInstance().restartDetection();
            }
        });
        builder.setNegativeButton(no, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                Prefs.getSharedPrefs().edit().putString(
                        Prefs.PREF_OBJECTDETECTION_PROCESSOR,"CPU").apply();
                ObjectDetectionManager.getInstance().restartDetection();
            }
        });
        builder.create().show();
    }

    private static void toast(String text) {
        Toaster.show(text);
    }
}