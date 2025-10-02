package com.atakmap.android.vans.overlay;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.MenuItem;
import android.view.View;
import android.widget.PopupMenu;

import com.atakmap.android.maps.MapView;
import com.atakmap.android.vans.plugin.R;
import com.atakmap.android.vans.prefs.Prefs;
import com.atakmap.android.vans.tflite.TFLiteUtil;
import com.atakmap.android.vans.tflite.model.TFLiteConfig;

public class ObjectDetectionMenu extends PopupMenu implements Prefs.PrefChangedListener {

    private final MenuItem detectionToggleItem;
    private final MenuItem classFilterDialogItem;
    private final MenuItem selectProcessorItem;

    private Context context;

    public ObjectDetectionMenu(Context context, View anchor) {
        super(new ContextThemeWrapper(context, R.style.detection_menu_style), anchor);
        this.context = context;

        getMenuInflater().inflate(R.menu.detection_menu, getMenu());

        detectionToggleItem = getMenu().findItem(R.id.menu_object_detection_toggle);
        classFilterDialogItem = getMenu().findItem(R.id.menu_object_detection_class_filter);
        selectProcessorItem = getMenu().findItem(R.id.menu_object_detection_select_processor);
        updateCheckbox();

        Prefs.addPrefChangedListener(this, Prefs.OBJECT_DETECTION_ENABLED, Prefs.OBJECT_DETECTION_MODEL_FILENAME);
    }

    public void setMenuActions(MenuActions actions) {
        setOnMenuItemClickListener(new OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                int id = item.getItemId();
                boolean handled = false;
                if (id == R.id.menu_object_detection_toggle) {
                    handled = actions.toggleDetection(!detectionToggleItem.isChecked());
                }
                if (id == R.id.menu_object_detection_select_model) {
                    handled = actions.selectModel();
                }
                if (id == R.id.menu_object_detection_import_model) {
                    handled = actions.importModel();
                }
                if (id == R.id.menu_object_detection_delete_model) {
                    handled = actions.deleteModel();
                }
                if (id == R.id.menu_object_detection_class_filter) {
                    onClassFilterClick();
                    handled = true;
                }
                if (id == R.id.menu_object_detection_edit_confidence) {
                    onEditConfidenceClick();
                    handled = true;
                }
                if (id == R.id.menu_object_detection_select_processor) {
                    onSelectProcessorClick();
                    handled = true;
                }
                updateCheckbox();
                return handled;
            }
        });
    }

    public void dispose() {
        Prefs.removePrefChangedListener(this);
    }

    private void updateCheckbox() {
        detectionToggleItem.setChecked(Prefs.getBoolean(Prefs.OBJECT_DETECTION_ENABLED));
        try {
            String modelFilename = Prefs.getModelFilename();
            TFLiteConfig config = TFLiteUtil.readConfig(context.getAssets(), modelFilename);
            if(config != null){
                int version = config.getVersion();
                TFLiteConfig.Algorithm algorithm = config.getAlgorithm();
                selectProcessorItem.setVisible(algorithm == TFLiteConfig.Algorithm.YOLO && version == 8);
            } else {
                selectProcessorItem.setVisible(false);
            }
        } catch (Exception e) {
            if (selectProcessorItem != null) {
                selectProcessorItem.setVisible(false);
            }
        }
    }

    @Override
    public void onPrefChanged(String prefKey, Object newVal) {
        updateCheckbox();
    }

    private void onClassFilterClick() {
        Prefs.showClassFilterDialog(MapView.getMapView().getContext(),context);
    }

    private void onEditConfidenceClick() {
        Prefs.showEditConfidenceDialog(MapView.getMapView().getContext(),context);
    }

    private void onSelectProcessorClick() {
        Prefs.showProcessorSelectDialog(MapView.getMapView().getContext(),context);
    }

    interface MenuActions {
        boolean toggleDetection(boolean newCheckState);
        boolean selectModel();
        boolean importModel();
//        boolean editModel();
        boolean deleteModel();
    }
}
