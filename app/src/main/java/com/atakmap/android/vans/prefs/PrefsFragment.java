package com.atakmap.android.vans.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.preference.Preference;

import com.atakmap.android.gui.PanCheckBoxPreference;
import com.atakmap.android.gui.PanEditTextPreference;
import com.atakmap.android.gui.PanListPreference;
import com.atakmap.android.preference.PluginPreferenceFragment;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.tflite.TFLiteUtil;

import java.util.Arrays;

@SuppressLint("ValidFragment")
public class PrefsFragment extends PluginPreferenceFragment {

    private final Context pluginCtx;
    private final Preference.OnPreferenceChangeListener validationListener;
    private final String subTitle;

    private PanListPreference modelFilenamePref;

    public PrefsFragment(Context pluginCtx, Preference.OnPreferenceChangeListener validationListener) {
        super(pluginCtx, R.xml.prefs);
        this.pluginCtx = pluginCtx;
        this.validationListener = validationListener;
        this.subTitle = super.getSubTitle("Tool Preferences", pluginCtx.getString(R.string.app_name));
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        PanCheckBoxPreference enabledPref =
                (PanCheckBoxPreference) findPreference(Prefs.OBJECT_DETECTION_ENABLED);
        PanEditTextPreference intervalPref =
                (PanEditTextPreference) findPreference(Prefs.OBJECT_DETECTION_INTERVAL);
        PanEditTextPreference maxErrorStreakPref =
                (PanEditTextPreference) findPreference(Prefs.OBJECT_DETECTION_MAX_ERROR_STREAK);

        modelFilenamePref = (PanListPreference) findPreference(Prefs.OBJECT_DETECTION_MODEL_FILENAME);
        modelFilenamePref.setValue(Prefs.getString(Prefs.OBJECT_DETECTION_MODEL_FILENAME));
        updateModelListEntries();

        Preference importModelPref = findPreference(Prefs.OBJECT_DETECTION_MODEL_FILENAME + "_import");
        importModelPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                Context dialogCtx = PrefsFragment.this.getActivity();
                TFLiteUtil.showModelImportDialog(pluginCtx, dialogCtx,
                        new TFLiteUtil.ImportCompleteListener() {
                            @Override
                            public void onImportComplete() {
                                updateModelListEntries();
                            }
                        });
                return true;
            }
        });

        Preference deleteModelPref = findPreference(Prefs.OBJECT_DETECTION_MODEL_FILENAME + "_delete");
        deleteModelPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                Context dialogCtx = PrefsFragment.this.getActivity();
                TFLiteUtil.showModelDeleteDialog(dialogCtx);
                return true;
            }
        });

        // Assign listener
        for (Preference p : Arrays.asList(
                enabledPref,
                intervalPref, maxErrorStreakPref,
                modelFilenamePref)) {
            p.setOnPreferenceChangeListener(validationListener);
        }
    }

    private void updateModelListEntries() {
        if (modelFilenamePref == null) return;
        String[] models = TFLiteUtil.getAllModelNames(pluginCtx);
        modelFilenamePref.setEntries(models);
        modelFilenamePref.setEntryValues(models);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateModelListEntries();
    }

    @Override
    public String getSubTitle() {
        return subTitle;
    }
}
