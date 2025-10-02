package com.atakmap.android.vans.tflite.dialog;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.TextView;

import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.gui.ImportFileBrowserDialog;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.tflite.TFLiteUtil;

import java.io.File;

public class ModelImportDialog {
    private static final String TAG = TFLiteUtil.TAG_PREFIX + "TFLiteConfigEditDialog";

    private final Context dialogCtx;

    private final View dialogView;
    private final AlertDialog dialog;
    private final ModelImportCallback callback;

    private File modelFile, labelFile;
    private boolean embeddedLabels;

    public ModelImportDialog(Context pluginCtx, Context dialogCtx, File modelFile, final ModelImportCallback callback) {
        this.dialogCtx = dialogCtx;

        this.modelFile = modelFile;
        this.labelFile = new File(modelFile.getAbsolutePath().replaceAll("\\.tflite",".txt"));
        this.embeddedLabels = !labelFile.exists();

        this.dialogView = initDialogView(pluginCtx);
        this.dialog = initDialog();
        this.callback = callback;
    }

    private View initDialogView(Context pluginCtx) {
        View v = PluginLayoutInflater.inflate(pluginCtx, R.layout.tflite_model_import_dialog);

        TextView
                tvModelFile = v.findViewById(R.id.tv_model_file),
                tvLabelFile = v.findViewById(R.id.tv_label_file);

        ImageButton
                btnModelFile = v.findViewById(R.id.btn_model_file),
                btnLabelFile = v.findViewById(R.id.btn_label_file);

        CheckBox cboxEmbedLabels = v.findViewById(R.id.cbox_labels);


        // == == init views == == //

        tvModelFile.setText(TFLiteUtil.shortSDPath(modelFile));

        if (embeddedLabels) {
            tvLabelFile.setText("No label file selected");
        } else {
            cboxEmbedLabels.setChecked(false);
            tvLabelFile.setText(TFLiteUtil.shortSDPath(labelFile));
            tvLabelFile.setVisibility(View.VISIBLE);
            btnLabelFile.setVisibility(View.VISIBLE);
        }


        // == == set listeners == == //

        btnModelFile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ImportFileBrowserDialog.show(
                        "Select a TFLite Model File",
                        new String[]{ TFLiteUtil.EXT_TFLITE },
                        new ImportFileBrowserDialog.DialogDismissed() {
                            @Override public void onDialogClosed() {}

                            @Override
                            public void onFileSelected(File file) {
                                modelFile = file;
                                tvModelFile.setText(TFLiteUtil.shortSDPath(file));
                            }
                        },
                        dialogCtx);
            }
        });

        btnLabelFile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ImportFileBrowserDialog.show(
                        "Select a TFLite Label Text File",
                        new String[]{ TFLiteUtil.EXT_TXT },
                        new ImportFileBrowserDialog.DialogDismissed() {
                            @Override public void onDialogClosed() {}

                            @Override
                            public void onFileSelected(File file) {
                                labelFile = file;
                                tvLabelFile.setText(TFLiteUtil.shortSDPath(file));
                            }
                        },
                        dialogCtx);
            }
        });

        cboxEmbedLabels.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
                embeddedLabels = b;
                int vis = b ? View.INVISIBLE : View.VISIBLE;
                tvLabelFile.setVisibility(vis);
                btnLabelFile.setVisibility(vis);
            }
        });

        return v;
    }

    private AlertDialog initDialog() {
        return new AlertDialog.Builder(dialogCtx)
                .setTitle("Import TFLite Model")
                .setView(dialogView)
                .setPositiveButton("Import", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        validateThenFinalizeConfig();
                    }
                })
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .create();
    }

    private void validateThenFinalizeConfig() {
        if (!embeddedLabels && (labelFile == null || !labelFile.exists())) {
            new AlertDialog.Builder(dialogCtx)
                    .setTitle("Invalid Import Configuration")
                    .setMessage("You indicated that labels are not embedded, but did not provide a valid label file.")
                    .setNeutralButton("Go Back", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialogInterface, int i) {
                            MapView.getMapView().post(new Runnable() {
                                @Override
                                public void run() {
                                    show();
                                }
                            });
                        }
                    })
                    .setNegativeButton("Cancel Import", null)
                    .create()
                    .show();
            return;
        }

        if (TFLiteUtil.sdFile(modelFile.getName()).exists()) {
            new AlertDialog.Builder(dialogCtx)
                    .setTitle("Overwrite Existing Model?")
                    .setMessage("A model with that filename already exists. Do you want to overwrite it?")
                    .setPositiveButton("Overwrite", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialogInterface, int i) {
                            finalizeImport();
                        }
                    })
                    .setNeutralButton("Go Back", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialogInterface, int i) {
                            MapView.getMapView().post(new Runnable() {
                                @Override
                                public void run() {
                                    show();
                                }
                            });
                        }
                    })
                    .setNegativeButton("Cancel Import", null)
                    .create()
                    .show();
            return;
        }

        finalizeImport();
    }

    private void finalizeImport() {
        callback.importFinalized(modelFile, embeddedLabels ? null : labelFile);
    }

    public void show() {
        dialog.show();
    }

    public interface ModelImportCallback {
        void importFinalized(File modelSrc, File labelSrc);
    }
}