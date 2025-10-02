package com.atakmap.android.vans.tflite.dialog;

import static com.atakmap.android.vans.tflite.model.TFLiteConfig.Algorithm.SSD;
import static com.atakmap.android.vans.tflite.model.TFLiteConfig.Algorithm.YOLO;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.gui.PluginSpinner;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.tflite.TFLiteUtil;
import com.atakmap.android.vans.tflite.model.TFLiteConfig;
import com.atakmap.android.vans.tflite.model.TFLiteConfig.Algorithm;
import com.atakmap.android.vans.util.Toaster;

import java.util.Arrays;

public class ConfigEditDialog {
    private static final String TAG = TFLiteUtil.TAG_PREFIX + "TFLiteConfigEditDialog";

    private final Context dialogCtx;

    private final View dialogView;
    private final AlertDialog dialog;
    private final ConfigEditCallback callback;

    private TFLiteConfig.Algorithm algorithm = SSD;
    private int version = YOLO.min;
    private boolean tiny;
    private boolean quantized;

    public ConfigEditDialog(Context pluginCtx, Context dialogCtx, TFLiteConfig config, @NonNull final ConfigEditCallback callback) {
        this.dialogCtx = dialogCtx;

        String[] parts = config.algorithm.split("v");
        try {
            algorithm = TFLiteConfig.Algorithm.valueOf(parts[0].trim());
        } catch (IllegalArgumentException ignored) {
            Toaster.show("'" + parts[0].trim() + "' is not a known TF algorithm");
        }
        if (parts.length > 1) {
            try {
                version = Integer.parseInt(parts[1]);
            } catch (NumberFormatException ignored) {
                Toaster.show("'" + parts[1] + "' is not a valid version number");
            }
        }

        tiny = config.isTiny;
        quantized = config.isQuantized;

        this.dialogView = initDialogView(pluginCtx);
        this.dialog = initDialog();
        this.callback = callback;
    }

    private View initDialogView(Context pluginCtx) {
        View v = PluginLayoutInflater.inflate(pluginCtx, R.layout.tflite_config_edit_dialog);

        TextView tvVersion = v.findViewById(R.id.tv_version);

        ImageButton
                btnYoloMinus = v.findViewById(R.id.btn_yolo_minus),
                btnYoloPlus  = v.findViewById(R.id.btn_yolo_plus);

        CheckBox
                cboxTiny = v.findViewById(R.id.cbox_tiny),
                cboxQuantized = v.findViewById(R.id.cbox_quantized);

        PluginSpinner spinAlgorithm = v.findViewById(R.id.spin_algorithm);
        ArrayAdapter<Algorithm> adapter = new ArrayAdapter<>(pluginCtx, android.R.layout.simple_spinner_item, Algorithm.values());
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinAlgorithm.setAdapter(adapter);

        v.findViewById(R.id.spin_algorithm_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                spinAlgorithm.performClick();
            }
        });

        View viewVersionControls = v.findViewById(R.id.view_version_controls);


        // == == init views == == //

        spinAlgorithm.setSelection(Arrays.asList(Algorithm.values()).indexOf(algorithm));
        tvVersion.setText(String.valueOf(version));

        viewVersionControls.setVisibility(algorithm.handleVersions ? View.VISIBLE : View.INVISIBLE);

        cboxTiny.setChecked(tiny);
        cboxQuantized.setChecked(quantized);


        // == == set listeners == == //

        btnYoloMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                incrementVersion(-1);
                tvVersion.setText(String.valueOf(version));
            }
        });

        btnYoloPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                incrementVersion(+1);
                tvVersion.setText(String.valueOf(version));
            }
        });

        cboxTiny.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
                tiny = b;
            }
        });

        cboxQuantized.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
                quantized = b;
            }
        });

        spinAlgorithm.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> adapterView) {}

            @Override
            public void onItemSelected(AdapterView<?> adapterView, View view, int i, long l) {
                algorithm = TFLiteConfig.Algorithm.values()[i];
                viewVersionControls.setVisibility(algorithm.handleVersions ? View.VISIBLE : View.INVISIBLE);
            }
        });

        return v;
    }

    private void incrementVersion(int offset) {
        version += offset;
        if (version < algorithm.min || algorithm.max < version) {
            version = Math.max(algorithm.min, Math.min(algorithm.max, version));
            Toaster.show(algorithm.name() + " versions " + algorithm.min + " - " + algorithm.max + " are supported");
        }
    }

    private AlertDialog initDialog() {
        return new AlertDialog.Builder(dialogCtx)
                .setTitle("Edit TFLite Config")
                .setView(dialogView)
                .setPositiveButton("Confirm", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        finalizeEdit();
                    }
                })
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .create();
    }

    private void finalizeEdit() {
        TFLiteConfig config = new TFLiteConfig();
        config.algorithm = algorithm.name() + (algorithm.handleVersions ? "v" + version : "");
        config.isTiny = tiny;
        config.isQuantized = quantized;
        callback.editFinalized(config);
    }

    public void show() {
        dialog.show();
    }

    public interface ConfigEditCallback {
        void editFinalized(TFLiteConfig config);
    }
}