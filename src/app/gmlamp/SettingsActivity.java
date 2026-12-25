package app.gmlamp;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;

/** Opened from the app icon: the Gitomat URL and the alert switches. */
public final class SettingsActivity extends Activity {

    // Permission request codes name the switch, so a result still finds it after recreation.
    private static final int REQUEST_IDLE = 1;
    private static final int REQUEST_UNREACHABLE = 2;
    private static final int REQUEST_ACTION = 3;

    private EditText urlField;
    private Switch idleSwitch;
    private Switch unreachableSwitch;
    private Switch actionSwitch;
    /** True while a permission result sets a switch, which is not a change by HC. */
    private boolean showingResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings);
        Notices.createChannels(this);

        urlField = findViewById(R.id.url);
        Button save = findViewById(R.id.save);
        if (savedInstanceState == null) {
            urlField.setText(LampWidget.dashboardUrl(this));
        }
        save.setOnClickListener(v -> saveUrl());

        idleSwitch = bindSwitch(R.id.notify_idle, LampWidget.KEY_NOTIFY_IDLE, REQUEST_IDLE);
        unreachableSwitch = bindSwitch(R.id.notify_unreachable, LampWidget.KEY_NOTIFY_UNREACHABLE,
                REQUEST_UNREACHABLE);
        actionSwitch = bindSwitch(R.id.notify_action, LampWidget.KEY_NOTIFY_ACTION, REQUEST_ACTION);
        bindGrace(R.id.idle_grace, LampWidget.KEY_IDLE_GRACE_MIN, Alerts.IDLE_GRACE_OPTIONS,
                Alerts.DEFAULT_IDLE_GRACE_MIN);
        bindGrace(R.id.unreachable_grace, LampWidget.KEY_UNREACHABLE_GRACE_MIN,
                Alerts.UNREACHABLE_GRACE_OPTIONS, Alerts.DEFAULT_UNREACHABLE_GRACE_MIN);

        findViewById(R.id.system_settings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also runs on coming back from Android's notification settings, where HC may have just
        // allowed notifications.
        requestRefresh();
    }

    private void saveUrl() {
        String url = urlField.getText().toString().trim();
        if (GmUrl.statusUrl(url) == null) {
            urlField.setError(getString(R.string.url_error));
            return;
        }
        urlField.setText(url);
        LampWidget.prefs(this).edit().putString(LampWidget.KEY_DASHBOARD_URL, url).apply();
        requestRefresh();
    }

    private Switch bindSwitch(int viewId, String key, int requestCode) {
        Switch view = findViewById(viewId);
        view.setChecked(LampWidget.prefs(this).getBoolean(key, false));
        view.setOnCheckedChangeListener((button, on) -> onSwitchChanged(key, requestCode, on));
        return view;
    }

    private void onSwitchChanged(String key, int requestCode, boolean on) {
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
        showingResult = false;
    }

    private void saveSwitch(String key, boolean on) {
        LampWidget.prefs(this).edit().putBoolean(key, on).apply();
        requestRefresh();
    }

    private void bindGrace(int viewId, String key, int[] options, int fallback) {
        Spinner spinner = findViewById(viewId);
        String[] labels = new String[options.length];
        for (int i = 0; i < options.length; i++) {
            labels[i] = getString(R.string.grace_minutes, options[i]);
        }
        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        SharedPreferences prefs = LampWidget.prefs(this);
        spinner.setSelection(Alerts.graceIndex(options, prefs.getInt(key, fallback), fallback));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                // Spinner also reports its first layout as a selection; only save real changes.
                int minutes = options[position];
                if (prefs.getInt(key, fallback) != minutes) {
                    prefs.edit().putInt(key, minutes).apply();
                    requestRefresh();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void requestRefresh() {
        sendBroadcast(new Intent(this, LampWidget.class).setAction(Refresh.ACTION));
    }
}
