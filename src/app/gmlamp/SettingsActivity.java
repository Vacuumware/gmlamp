package app.gmlamp;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

/** Opened from the app icon: the Gitomat URL and the alert switches. */
public final class SettingsActivity extends Activity {

    // Permission request codes name the switch, so a result still finds it after recreation.
    private static final int REQUEST_IDLE = 1;
    private static final int REQUEST_UNREACHABLE = 2;
    private static final int REQUEST_ACTION = 3;

    private static final String STATE_DIALOG = "dialog";
    private static final String STATE_URL_TEXT = "url_text";
    private static final String DIALOG_URL = "url";

    /** A Delay row: the preference it sets, the choices it offers, and its views. */
    private static final class Grace {
        final String key;
        final int[] options;
        final int fallback;
        final int rowId;
        final int summaryId;

        Grace(String key, int[] options, int fallback, int rowId, int summaryId) {
            this.key = key;
            this.options = options;
            this.fallback = fallback;
            this.rowId = rowId;
            this.summaryId = summaryId;
        }
    }

    private static final Grace IDLE_GRACE = new Grace(LampWidget.KEY_IDLE_GRACE_MIN,
            Alerts.IDLE_GRACE_OPTIONS, Alerts.DEFAULT_IDLE_GRACE_MIN,
            R.id.idle_grace_row, R.id.idle_grace_summary);
    private static final Grace UNREACHABLE_GRACE = new Grace(LampWidget.KEY_UNREACHABLE_GRACE_MIN,
            Alerts.UNREACHABLE_GRACE_OPTIONS, Alerts.DEFAULT_UNREACHABLE_GRACE_MIN,
            R.id.unreachable_grace_row, R.id.unreachable_grace_summary);

    private TextView urlSummary;
    private Switch idleSwitch;
    private Switch unreachableSwitch;
    private Switch actionSwitch;
    /** True while a permission result sets a switch, which is not a change by HC. */
    private boolean showingResult;

    private AlertDialog dialog;
    /** {@link #DIALOG_URL}, a {@link Grace#key}, or null: kept to reopen the dialog after rotation. */
    private String dialogName;
    /** The URL dialog's field, while that dialog is open. */
    private EditText urlField;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings);
        Notices.createChannels(this);
        constrainWidth();

        urlSummary = findViewById(R.id.url_summary);
        showUrl();
        findViewById(R.id.url_row).setOnClickListener(
                v -> showUrlDialog(LampWidget.dashboardUrl(this)));

        idleSwitch = bindSwitch(R.id.notify_idle, LampWidget.KEY_NOTIFY_IDLE, REQUEST_IDLE);
        unreachableSwitch = bindSwitch(R.id.notify_unreachable, LampWidget.KEY_NOTIFY_UNREACHABLE,
                REQUEST_UNREACHABLE);
        actionSwitch = bindSwitch(R.id.notify_action, LampWidget.KEY_NOTIFY_ACTION, REQUEST_ACTION);
        findViewById(IDLE_GRACE.rowId).setOnClickListener(v -> showGraceDialog(IDLE_GRACE));
        findViewById(UNREACHABLE_GRACE.rowId).setOnClickListener(
                v -> showGraceDialog(UNREACHABLE_GRACE));
        showGraceRows();

        findViewById(R.id.system_settings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));

        if (savedInstanceState != null) {
            restoreDialog(savedInstanceState);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also runs on coming back from Android's notification settings, where HC may have just
        // allowed notifications.
        requestRefresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (dialogName != null) {
            outState.putString(STATE_DIALOG, dialogName);
        }
        if (urlField != null) {
            outState.putString(STATE_URL_TEXT, urlField.getText().toString());
        }
    }

    @Override
    protected void onDestroy() {
        // The state is already saved; dismissing here keeps the window from leaking.
        if (dialog != null) {
            dialog.dismiss();
        }
        super.onDestroy();
    }

    /**
     * LinearLayout has no maxWidth, so the content's width is capped here. Rotation recreates the
     * activity, so the width read here is always the current one.
     */
    private void constrainWidth() {
        int max = getResources().getDimensionPixelSize(R.dimen.settings_max_width);
        float density = getResources().getDisplayMetrics().density;
        if (getResources().getConfiguration().screenWidthDp * density > max) {
            findViewById(R.id.content).getLayoutParams().width = max;
        }
    }

    private void restoreDialog(Bundle state) {
        String name = state.getString(STATE_DIALOG);
        if (DIALOG_URL.equals(name)) {
            showUrlDialog(state.getString(STATE_URL_TEXT, LampWidget.dashboardUrl(this)));
        } else if (IDLE_GRACE.key.equals(name)) {
            showGraceDialog(IDLE_GRACE);
        } else if (UNREACHABLE_GRACE.key.equals(name)) {
            showGraceDialog(UNREACHABLE_GRACE);
        }
    }

    private void openDialog(AlertDialog newDialog, String name) {
        dialog = newDialog;
        dialogName = name;
        newDialog.setOnDismissListener(d -> {
            if (dialog == newDialog) {
                dialog = null;
                dialogName = null;
                urlField = null;
            }
        });
        newDialog.show();
    }

    private void showUrl() {
        String url = LampWidget.dashboardUrl(this);
        urlSummary.setText(url.isEmpty() ? getString(R.string.url_not_set) : url);
    }

    private void showUrlDialog(String text) {
        View body = getLayoutInflater().inflate(R.layout.url_dialog, null);
        EditText field = body.findViewById(R.id.url);
        field.setText(text);
        field.setSelection(field.length());
        AlertDialog urlDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.url_label)
                .setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                // Set after show() instead, so an invalid URL keeps the dialog open.
                .setPositiveButton(R.string.save, null)
                .create();
        urlDialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        openDialog(urlDialog, DIALOG_URL);
        urlField = field;
        urlDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> saveUrl());
        field.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            saveUrl();
            return true;
        });
    }

    private void saveUrl() {
        String url = urlField.getText().toString().trim();
        if (GmUrl.statusUrl(url) == null) {
            urlField.setError(getString(R.string.url_error));
            return;
        }
        LampWidget.prefs(this).edit().putString(LampWidget.KEY_DASHBOARD_URL, url).apply();
        showUrl();
        requestRefresh();
        dialog.dismiss();
    }

    private Switch bindSwitch(int viewId, String key, int requestCode) {
        Switch view = findViewById(viewId);
        view.setChecked(LampWidget.prefs(this).getBoolean(key, false));
        view.setOnCheckedChangeListener((button, on) -> onSwitchChanged(key, requestCode, on));
        return view;
    }

    private void onSwitchChanged(String key, int requestCode, boolean on) {
        // Also for a permission result, which can turn a switch back off.
        showGraceRows();
        if (showingResult) {
            return;
        }
        if (on && needsPermission()) {
            // Not saved yet, so no refresh can act on it before HC answers the dialog.
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, requestCode);
            return;
        }
        saveSwitch(key, on);
    }

    private boolean needsPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        Switch view = switchFor(requestCode);
        if (view == null) {
            return;
        }
        // An empty result means the dialog was cancelled.
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            saveSwitch(keyFor(requestCode), true);
        }
        showChecked(view, granted);
    }

    private Switch switchFor(int requestCode) {
        switch (requestCode) {
            case REQUEST_IDLE:
                return idleSwitch;
            case REQUEST_UNREACHABLE:
                return unreachableSwitch;
            case REQUEST_ACTION:
                return actionSwitch;
            default:
                return null;
        }
    }

    private static String keyFor(int requestCode) {
        switch (requestCode) {
            case REQUEST_IDLE:
                return LampWidget.KEY_NOTIFY_IDLE;
            case REQUEST_UNREACHABLE:
                return LampWidget.KEY_NOTIFY_UNREACHABLE;
            default:
                return LampWidget.KEY_NOTIFY_ACTION;
        }
    }

    private void showChecked(Switch view, boolean on) {
        showingResult = true;
        view.setChecked(on);
        // setChecked does not call the listener when nothing changes, so update the rows here too.
        showGraceRows();
        showingResult = false;
    }

    private void saveSwitch(String key, boolean on) {
        LampWidget.prefs(this).edit().putBoolean(key, on).apply();
        requestRefresh();
    }

    private void showGraceRows() {
        showGraceRow(IDLE_GRACE, idleSwitch.isChecked());
        showGraceRow(UNREACHABLE_GRACE, unreachableSwitch.isChecked());
    }

    private void showGraceRow(Grace grace, boolean enabled) {
        ViewGroup row = findViewById(grace.rowId);
        TextView summary = row.findViewById(grace.summaryId);
        summary.setText(getString(R.string.grace_minutes, storedGrace(grace)));
        // Each child too, so the text takes the theme's dimmed disabled colour.
        row.setEnabled(enabled);
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).setEnabled(enabled);
        }
    }

    private int storedGrace(Grace grace) {
        int stored = LampWidget.prefs(this).getInt(grace.key, grace.fallback);
        return Alerts.graceMin(grace.options, stored, grace.fallback);
    }

    private void showGraceDialog(Grace grace) {
        String[] labels = new String[grace.options.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = getString(R.string.grace_minutes, grace.options[i]);
        }
        int checked = Alerts.graceIndex(grace.options, storedGrace(grace), grace.fallback);
        openDialog(new AlertDialog.Builder(this)
                .setTitle(R.string.delay)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    saveGrace(grace, grace.options[which]);
                    d.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create(), grace.key);
    }

    private void saveGrace(Grace grace, int minutes) {
        LampWidget.prefs(this).edit().putInt(grace.key, minutes).apply();
        showGraceRows();
        requestRefresh();
    }

    private void requestRefresh() {
        sendBroadcast(new Intent(this, LampWidget.class).setAction(Refresh.ACTION));
    }
}
