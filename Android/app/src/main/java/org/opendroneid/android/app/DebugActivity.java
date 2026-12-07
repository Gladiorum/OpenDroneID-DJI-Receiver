// Modified for the OpenDroneID Receiver customization. Add landscape monitoring, local encounter controls, upstream attribution, and bounded track management.

/*
 * Copyright (C) 2019 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.app;

import android.Manifest;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.RequiresApi;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.FragmentTransaction;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.snackbar.Snackbar;

import org.opendroneid.android.Constants;
import org.opendroneid.android.PermissionUtils;
import org.opendroneid.android.R;
import org.opendroneid.android.log.LogWriter;
import org.opendroneid.android.bluetooth.BluetoothScanner;
import org.opendroneid.android.bluetooth.WiFiNaNScanner;
import org.opendroneid.android.bluetooth.WiFiBeaconScanner;
import org.opendroneid.android.data.AircraftObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

public class DebugActivity extends AppCompatActivity {

    private AircraftViewModel mModel;

    private LocationManager locationManager;
    private final LocationListener receiverLocationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            mModel.dataManager.receiverLocation = location;
        }

        // Android 10 requires this callback even when the app ignores provider status.
        @SuppressWarnings("deprecation")
        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {}

        @Override
        public void onProviderEnabled(@NonNull String provider) {}

        @Override
        public void onProviderDisabled(@NonNull String provider) {}
    };

    private static final String TAG = DebugActivity.class.getSimpleName();

    public static final String SHARED_PREF_NAME = "DebugActivity";
    public static final String SHARED_PREF_ENABLE_LOG = "EnableLog";
    public static final String SHARED_PREF_ENABLE_RIDF_LOG = "EnableRidfLog";
    private MenuItem mMenuLogItem;

    private Handler handler;
    private Runnable runnableCode;

    private ActivityResultLauncher<String> historyExportLauncher;
    private TextView monitoringStatus;
    private ActivityResultLauncher<Intent> bluetoothEnableLauncher;
    private ActivityResultLauncher<Intent> wifiEnableLauncher;

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.main_menu, menu);
        menu.findItem(R.id.monitor_toggle).setTitle(mModel.monitoring.enabled()
                ? R.string.monitor_label_stop : R.string.monitor_label_start);
        mMenuLogItem = menu.findItem(R.id.menu_log);
        mMenuLogItem.setChecked(getLogEnabled());
        menu.findItem(R.id.menu_ridf_log).setChecked(getRidfLogEnabled());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            checkBluetoothSupport(menu);
            checkNaNSupport(menu);
        }
        checkWiFiSupport(menu);
        return true;
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private void checkBluetoothSupport(Menu menu) {
        Object object = getSystemService(BLUETOOTH_SERVICE);
        if (object == null)
            return;
        BluetoothAdapter bluetoothAdapter = ((android.bluetooth.BluetoothManager) object).getAdapter();

        if (bluetoothAdapter.isLeCodedPhySupported()) {
            menu.findItem(R.id.coded_phy).setTitle(getString(R.string.coded_phy_supported));
        }
        if (bluetoothAdapter.isLeExtendedAdvertisingSupported()) {
            menu.findItem(R.id.extended_advertising).setTitle(getString(R.string.ea_supported));
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private void checkNaNSupport(Menu menu) {
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)) {
            menu.findItem(R.id.wifi_nan).setTitle(getString(R.string.nan_supported));
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private void checkWiFiSupport(Menu menu) {
        menu.findItem(R.id.wifi_beacon_scan).setTitle(getString(R.string.wifi_beacon_scan_supported));
    }

    private void showHelpMenu() {
        HelpMenu helpMenu = HelpMenu.newInstance();
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        helpMenu.show(transaction, getString(R.string.Help));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.monitor_toggle) {
            boolean start = !mModel.monitoring.enabled();
            if (!start)
                mModel.stopReception();
            mModel.monitoring.setEnabled(start);
            if (start)
                mModel.startReception();
            applyMonitoringWindow();
            invalidateOptionsMenu();
            return true;
        } else if (id == R.id.monitor_status) {
            showMonitoringStatus();
            return true;
        } else if (id == R.id.monitor_settings) {
            showMonitoringSettings();
            return true;
        } else if (id == R.id.monitor_history) {
            mModel.monitoring.recent(history -> {
                if (isFinishing() || isDestroyed())
                    return;
                new AlertDialog.Builder(this).setTitle("Recent detections")
                        .setMessage(history)
                        .setPositiveButton("Export CSV", (dialog, which) ->
                                historyExportLauncher.launch("remote-id-detections.csv"))
                        .setNegativeButton(android.R.string.ok, null)
                        .show();
            });
            return true;
        } else if (id == R.id.clear) {
            mModel.dataManager.getAircraft().clear();
            mModel.setAllAircraft(mModel.dataManager.getAircraft());
            LogWriter.bumpSession();
            return true;
        } else if (id == R.id.help) {
            showHelpMenu();
            return true;
        } else if (id == R.id.receiver_about) {
            AlertDialog about = new AlertDialog.Builder(this)
                    .setTitle(R.string.receiver_about_title)
                    .setMessage(getString(R.string.receiver_about_message, getString(R.string.app_version)))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            TextView message = about.findViewById(android.R.id.message);
            if (message != null)
                android.text.util.Linkify.addLinks(message, android.text.util.Linkify.WEB_URLS);
            return true;
        } else if (id == R.id.menu_log) {
            boolean enabled = !getLogEnabled();
            setLogEnabled(enabled);
            mMenuLogItem.setChecked(enabled);
            if (enabled) {
                createNewLogfile();
                if (mModel.wiFiNaNScanner != null)
                    mModel.wiFiNaNScanner.setLogger(mModel.logger);
                if (mModel.wiFiBeaconScanner != null)
                    mModel.wiFiBeaconScanner.setLogger(mModel.logger);
            } else {
                if (mModel.logger != null) {
                    mModel.logger.close();
                    mModel.logger = null;
                }
                mModel.btScanner.setLogger(null);
                if (mModel.wiFiNaNScanner != null)
                    mModel.wiFiNaNScanner.setLogger(null);
                if (mModel.wiFiBeaconScanner != null)
                    mModel.wiFiBeaconScanner.setLogger(null);
            }
            return true;
        } else if (id == R.id.menu_ridf_log) {
            boolean enabled = !getRidfLogEnabled();
            getSharedPreferences(SHARED_PREF_NAME, 0).edit()
                    .putBoolean(SHARED_PREF_ENABLE_RIDF_LOG, enabled).apply();
            item.setChecked(enabled);
            // Takes effect on a new log file; restart the current one if logging
            if (getLogEnabled()) {
                if (mModel.logger != null)
                    mModel.logger.close();
                mModel.logger = null;
                createNewLogfile();
                if (mModel.wiFiNaNScanner != null)
                    mModel.wiFiNaNScanner.setLogger(mModel.logger);
                if (mModel.wiFiBeaconScanner != null)
                    mModel.wiFiBeaconScanner.setLogger(mModel.logger);
            }
            return true;
        } else if (id == R.id.log_location) {
            String message;
            if (mModel.logger != null && mModel.logger.isAccepting())
                message = getString(R.string.Logging_to) + mModel.loggerFile;
            else
                message = getString(R.string.Logging_not_activated);
            showToast(message);
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    boolean getLogEnabled() {
        SharedPreferences pref = getSharedPreferences(SHARED_PREF_NAME, 0);
        return pref.getBoolean(SHARED_PREF_ENABLE_LOG, false);
    }

    boolean getRidfLogEnabled() {
        SharedPreferences pref = getSharedPreferences(SHARED_PREF_NAME, 0);
        return pref.getBoolean(SHARED_PREF_ENABLE_RIDF_LOG, false);
    }

    void setLogEnabled(boolean enabled) {
        SharedPreferences pref = getSharedPreferences(SHARED_PREF_NAME, 0);
        pref.edit().putBoolean(SHARED_PREF_ENABLE_LOG, enabled).apply();
    }

    private File getLoggerFile() {
        File dir = getExternalFilesDir(null);
        if (dir == null)
            dir = getFilesDir();
        String pattern = "yyyy-MM-dd_HH-mm-ss.SSS";
        SimpleDateFormat date = new SimpleDateFormat(pattern, Locale.US);
        return new File(dir, "log_" + date.format(new Date()) + ".csv");
    }

    private void createNewLogfile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                Log.e(TAG, "createNewLogfile:  Did not get BLUETOOTH_SCAN or BLUETOOTH_CONNECT");
                showToast(getString(R.string.nearby_not_granted));
                forceStopApp();
                return;
            }
        }
        mModel.loggerFile = getLoggerFile();

        mModel.logger = new LogWriter(mModel.loggerFile, getRidfLogEnabled());
        mModel.btScanner.setLogger(mModel.logger);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        historyExportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null)
                        mModel.monitoring.export(uri, success -> showToast(success
                                ? "Detection history exported" : "Detection history export failed"));
                });

        bluetoothEnableLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
                                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                            Log.d(TAG, "bluetoothEnableLauncher: call request permission");
                            requestLocationPermission(Constants.FINE_LOCATION_PERMISSION_REQUEST_CODE);
                        } else {
                            initialize();
                        }
                    } else {
                        Log.e(TAG, "bluetoothEnableLauncher: User declined to enable Bluetooth, exit the app.");
                        showToast(getString(R.string.bt_not_enabled_leaving));
                        forceStopApp();
                    }
                }
        );

        wifiEnableLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    WifiManager wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (!wifiManager.isWifiEnabled()) {
                        Log.e(TAG, "wifiEnableLauncher: User declined to enable WiFi, exit the app.");
                        showToast(getString(R.string.wifi_not_enabled_leaving));
                        forceStopApp();
                    }
                }
        );

        setContentView(R.layout.activity_debug);
        mModel = new ViewModelProvider(this).get(AircraftViewModel.class);

        updateReceiverLayout(getResources().getConfiguration());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Log.d(TAG, "onCreate: TIRAMISU");
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "onCreate: Requesting NEARBY_WIFI_DEVICES");
                ActivityCompat.requestPermissions(this, new String[] { Manifest.permission.NEARBY_WIFI_DEVICES }, Constants.REQUEST_NEARBY_WIFI_DEVICES_PERMISSION);
                return;
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Log.d(TAG, "onCreate: S version");
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "onCreate: Requesting BLUETOOTH_SCAN");
                ActivityCompat.requestPermissions(this, new String[] { Manifest.permission.BLUETOOTH_SCAN }, Constants.REQUEST_BLUETOOTH_PERMISSION_SCAN);
                return;
            }
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "onCreate: Requesting BLUETOOTH_CONNECT");
                ActivityCompat.requestPermissions(this, new String[] { Manifest.permission.BLUETOOTH_CONNECT }, Constants.REQUEST_BLUETOOTH_PERMISSION_CONNECT);
                return;
            }
        }

        finalizeOnCreate();
    }

    @SuppressWarnings("deprecation")
    private void finalizeOnCreate() {
        Log.d(TAG, "finalizeOnCreate");
        if (mModel.btScanner == null) {
            mModel.btScanner = new BluetoothScanner(getApplicationContext(), mModel.dataManager);
            if (getLogEnabled())
                createNewLogfile();
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)) {
            WifiManager wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (!wifiManager.isWifiEnabled()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent panelIntent = new Intent(Settings.Panel.ACTION_WIFI);
                    wifiEnableLauncher.launch(panelIntent);
                } else {
                    wifiManager.setWifiEnabled(true);
                }
            }
        }

        BluetoothAdapter bluetoothAdapter = mModel.btScanner.getBluetoothAdapter();
        if (bluetoothAdapter != null) {
            // Is Bluetooth turned on?
            if (!bluetoothAdapter.isEnabled()) {
                // Prompt user to turn on Bluetooth (logic continues in result launcher).
                Intent enableBtIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
                bluetoothEnableLauncher.launch(enableBtIntent);
            } else {
                // Check permission
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
                        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    Log.d(TAG, "finalizeOnCreate: Requesting FINE_LOCATION_PERMISSION_REQUEST_CODE permission");
                    requestLocationPermission(Constants.FINE_LOCATION_PERMISSION_REQUEST_CODE);
                } else {
                    initialize();
                }
            }
        } else {
            Log.e(TAG, "finalizeOnCreate: Bluetooth is not supported");
            showToast(getString(R.string.bt_not_supported));
            forceStopApp();
            return;
        }

        locationManager = getSystemService(LocationManager.class);
    }

    private void initialize() {
        mModel.setAllAircraft(mModel.dataManager.getAircraft());

        final Observer<Set<AircraftObject>> listObserver = airCrafts -> {
            if (airCrafts == null)
                return;
            setTitle(String.format(Locale.US, "%d drones", airCrafts.size()));
        };

        mModel.getAllAircraft().observe(this, listObserver);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mModel.wiFiNaNScanner == null)
            mModel.wiFiNaNScanner = new WiFiNaNScanner(getApplicationContext(), mModel.dataManager, mModel.logger);

        if (mModel.wiFiBeaconScanner == null)
            mModel.wiFiBeaconScanner = new WiFiBeaconScanner(getApplicationContext(), mModel.dataManager, mModel.logger);

        if (getSupportFragmentManager().findFragmentById(R.id.holder) == null)
            addDeviceList();

        if (getSupportFragmentManager().findFragmentById(R.id.mapView) == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.mapView, new AircraftOsMapView())
                    .commitNow();
        }
        if (handler != null) {
            mModel.startReception();
            applyMonitoringWindow();
        }
    }

    public void addDeviceList() {
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.holder, new DeviceList()).commitAllowingStateLoss();
    }

    @Override
    protected void onResume() {
        Log.d(TAG, "onResume");

        // Wake the main Activity thread regularly, to update time counters and other UI elements
        handler = new Handler(Looper.getMainLooper());
        runnableCode = () -> {
            if (mModel.dataManager.expireAircraft(android.os.SystemClock.elapsedRealtimeNanos()))
                mModel.setAllAircraft(mModel.dataManager.getAircraft());
            for (AircraftObject aircraft : mModel.dataManager.aircraft.values()) {
                aircraft.updateShadowBasicId();
                aircraft.connection.setValue(aircraft.connection.getValue());
            }
            refreshMonitoringStatus();
            handler.postDelayed(runnableCode, 1000);
        };
        handler.post(runnableCode);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            if (locationManager != null &&
                    locationManager.getAllProviders().contains(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                        5000, 0, receiverLocationListener, Looper.getMainLooper());
            }
        }

        mModel.startReception();
        applyMonitoringWindow();
        super.onResume();
    }

    @Override
    protected void onPause() {
        Log.d(TAG, "onPause");
        handler.removeCallbacks(runnableCode);
        handler = null;
        if (locationManager != null)
            locationManager.removeUpdates(receiverLocationListener);
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (!isChangingConfigurations())
            mModel.stopReception();
        applyMonitoringWindow();
        super.onStop();
    }

    private void applyMonitoringWindow() {
        if (mModel.isReceiving())
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int brightness = mModel.monitoring.preferences.getInt("brightness", 0);
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.screenBrightness = brightness == 0 ? -1f : brightness / 100f;
        getWindow().setAttributes(attributes);
    }

    private LinearLayout monitoringPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        panel.setPadding(padding, padding / 2, padding, padding / 2);
        return panel;
    }

    private void showMonitoringStatus() {
        LinearLayout panel = monitoringPanel();
        monitoringStatus = new TextView(this);
        monitoringStatus.setTextIsSelectable(true);
        panel.addView(monitoringStatus);
        refreshMonitoringStatus();
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.monitor_label_status)
                .setView(panel).setPositiveButton(android.R.string.ok, null).create();
        dialog.setOnDismissListener(ignored -> monitoringStatus = null);
        dialog.show();
    }

    private void refreshMonitoringStatus() {
        if (monitoringStatus == null)
            return;
        MonitoringSession monitor = mModel.monitoring;
        long uptime = monitor.uptimeSeconds();
        String state = mModel.isReceiving() ? "Monitoring"
                : monitor.enabled() ? "Waiting for receiver" : "Monitoring stopped";
        monitoringStatus.setText(String.format(Locale.US,
                "%s\nActive uptime: %d:%02d:%02d\nUnique aircraft: %d\nLast Remote ID packet: %s\n\n%s%s",
                state, uptime / 3600, uptime / 60 % 60, uptime % 60, monitor.uniqueCount(),
                monitor.packetStatus(), mModel.scannerStatus(),
                monitor.limitStatus() + (monitor.hasStorageError() ? "\nDetection history write failed" : "")));
    }

    private void showMonitoringSettings() {
        MonitoringSession monitor = mModel.monitoring;
        SharedPreferences preferences = monitor.preferences;
        LinearLayout panel = monitoringPanel();
        SeekBar brightness = monitoringSlider(panel, 100, preferences.getInt("brightness", 0),
                value -> value == 0 ? "Brightness: system" : "Brightness: " + value + "%");
        CheckBox alerts = new CheckBox(this);
        alerts.setText(R.string.monitor_label_audible_alerts);
        alerts.setChecked(preferences.getBoolean("alerts", true));
        panel.addView(alerts);
        TextView soundLabel = new TextView(this);
        soundLabel.setText(R.string.monitor_label_alert_sound);
        panel.addView(soundLabel);
        Spinner sound = new Spinner(this);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"Bell", "Ding", "Chime", "System notification"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sound.setAdapter(choices);
        sound.setSelection(preferences.getInt("sound", 0));
        panel.addView(sound);
        SeekBar volume = monitoringSlider(panel, 100, preferences.getInt("volume", 70),
                value -> "Alert volume: " + value + "%");
        Button preview = new Button(this);
        preview.setText(R.string.monitor_label_preview_sound);
        preview.setOnClickListener(view -> monitor.play(sound.getSelectedItemPosition(), volume.getProgress()));
        panel.addView(preview);
        SeekBar timeout = monitoringSlider(panel, 239, preferences.getInt("timeout", 60) / 15 - 1,
                value -> "Re-detection after " + (value + 1) * 15 + " s without packets");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle(R.string.monitor_label_settings).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Save", (dialog, which) -> {
                    preferences.edit().putInt("brightness", brightness.getProgress())
                            .putBoolean("alerts", alerts.isChecked())
                            .putInt("sound", sound.getSelectedItemPosition())
                            .putInt("volume", volume.getProgress())
                            .putInt("timeout", (timeout.getProgress() + 1) * 15).apply();
                    applyMonitoringWindow();
                }).show();
    }

    private interface SliderLabel {
        String apply(int value);
    }

    private SeekBar monitoringSlider(LinearLayout panel, int max, int progress,
                                     SliderLabel labelText) {
        TextView label = new TextView(this);
        label.setText(labelText.apply(progress));
        panel.addView(label);
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(label.getText());
        slider.setMax(max);
        slider.setProgress(progress);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                label.setText(labelText.apply(value));
                slider.setContentDescription(label.getText());
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        panel.addView(slider);
        return slider;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateReceiverLayout(newConfig);
    }

    private void updateReceiverLayout(Configuration configuration) {
        LinearLayout layout = findViewById(R.id.receiver_layout);
        boolean landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE;
        layout.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        View map = findViewById(R.id.map_pane);
        View aircraft = findViewById(R.id.holder);
        int fill = LinearLayout.LayoutParams.MATCH_PARENT;
        if (landscape) {
            map.setLayoutParams(new LinearLayout.LayoutParams(0, fill, 3));
            aircraft.setLayoutParams(new LinearLayout.LayoutParams(0, fill, 2));
        } else {
            map.setLayoutParams(new LinearLayout.LayoutParams(fill, 0, 1));
            aircraft.setLayoutParams(new LinearLayout.LayoutParams(fill,
                    getResources().getDimensionPixelSize(R.dimen.aircraft_panel_height)));
        }
        Log.d(TAG, "Receiver layout: " + (landscape ? "landscape" : "portrait")
                + " " + configuration.screenWidthDp + "x" + configuration.screenHeightDp + "dp");
    }

    public void requestLocationPermission(int requestCode) {
        Log.d(TAG, "requestLocationPermission: request permission");

        // Location permission has not been granted yet, request it.
        PermissionUtils.requestPermission(this, requestCode,
                Manifest.permission.ACCESS_FINE_LOCATION, false);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == Constants.FINE_LOCATION_PERMISSION_REQUEST_CODE) {
            Log.d(TAG, "onRequestPermissionsResult: back from request FINE_LOCATION");
            if (PermissionUtils.isPermissionGranted(permissions, grantResults,
                    Manifest.permission.ACCESS_FINE_LOCATION)) {
                initialize();
            } else {
                Log.e(TAG, "onRequestPermissionsResult: Did not get ACCESS_FINE_LOCATION");
                showToast(getString(R.string.permission_required_toast));
                forceStopApp();
                return;
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Log.d(TAG, "onRequestPermissionsResult: TIRAMISU");
            if (requestCode == Constants.REQUEST_NEARBY_WIFI_DEVICES_PERMISSION) {
                Log.d(TAG, "onRequestPermissionsResult: REQUEST_NEARBY_WIFI_DEVICES_PERMISSION");
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "onRequestPermissionsResult: Did not get NEARBY_WIFI_DEVICES");
                    showToast(getString(R.string.nearby_not_granted));
                    forceStopApp();
                    return;
                }
                else
                {
                    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
                        finalizeOnCreate();
                    } else {
                        Log.d(TAG, "onRequestPermissionsResult: Requesting BLUETOOTH_SCAN");
                        ActivityCompat.requestPermissions(this, new String[] { Manifest.permission.BLUETOOTH_SCAN }, Constants.REQUEST_BLUETOOTH_PERMISSION_SCAN);
                        return;
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Log.d(TAG, "onRequestPermissionsResult: S version");
            if (requestCode == Constants.REQUEST_BLUETOOTH_PERMISSION_SCAN) {
                Log.d(TAG, "onRequestPermissionsResult: REQUEST_BLUETOOTH_PERMISSION_SCAN");
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "onRequestPermissionsResult: Did not get BLUETOOTH_SCAN");
                    showToast(getString(R.string.nearby_not_granted));
                    forceStopApp();
                    return;
                }
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                    finalizeOnCreate();
                } else {
                    Log.d(TAG, "onRequestPermissionsResult: Requesting BLUETOOTH_CONNECT");
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.BLUETOOTH_CONNECT}, Constants.REQUEST_BLUETOOTH_PERMISSION_CONNECT);
                }
            }
            if (requestCode == Constants.REQUEST_BLUETOOTH_PERMISSION_CONNECT) {
                Log.d(TAG, "onRequestPermissionsResult: REQUEST_BLUETOOTH_PERMISSION_CONNECT");
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "onRequestPermissionsResult: Did not get BLUETOOTH_CONNECT");
                    showToast(getString(R.string.nearby_not_granted));
                    forceStopApp();
                    return;
                }
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
                    finalizeOnCreate();
                } else {
                    Log.d(TAG, "onRequestPermissionsResult: Requesting BLUETOOTH_SCAN");
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.BLUETOOTH_SCAN}, Constants.REQUEST_BLUETOOTH_PERMISSION_SCAN);
                }
            }
        }
    }

    void showToast(String message) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R)
            Toast.makeText(getBaseContext(), message, Toast.LENGTH_LONG).show();
        else {
            Snackbar snackbar = Snackbar.make(findViewById(android.R.id.content).getRootView(), message, Snackbar.LENGTH_LONG);
            View snackView = snackbar.getView();
            TextView snackTextView = snackView.findViewById(com.google.android.material.R.id.snackbar_text);
            snackTextView.setMaxLines(5);
            snackbar.show();
        }
    }

    void forceStopApp() {
        new Thread(() -> {
            try {
                Thread.sleep(3000);
            }
            catch (Exception ignored) { }
            finish();
        }).start();
    }
}
