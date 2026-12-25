package app.gmlamp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

/** Opened from the app icon: shows and saves the Gitomat URL. */
public final class SettingsActivity extends Activity {

    private EditText urlField;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings);
        urlField = findViewById(R.id.url);
        Button save = findViewById(R.id.save);
        if (savedInstanceState == null) {
            urlField.setText(LampWidget.dashboardUrl(this));
        }
        save.setOnClickListener(v -> saveUrl());
    }

    @Override
    protected void onResume() {
        super.onResume();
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

    private void requestRefresh() {
        sendBroadcast(new Intent(this, LampWidget.class).setAction(Refresh.ACTION));
    }
}
