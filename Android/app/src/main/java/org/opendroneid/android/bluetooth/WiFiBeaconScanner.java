// Modified for the OpenDroneID Receiver customization. Validate beacon data and manage scan timing, health, and activity state.

/*
 * Copyright (C) 2021 Skydio Inc
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License. *
 */

package org.opendroneid.android.bluetooth;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.RequiresApi;
import androidx.core.app.ActivityCompat;

import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.opendroneid.android.Constants;
import org.opendroneid.android.log.LogMessageEntry;
import org.opendroneid.android.log.LogWriter;

public class WiFiBeaconScanner {
    private static final int ScanTimerInterval = 2;
    private static final long MIN_RESULTS_INTERVAL_MILLIS = 400;
    private static final int[] DRI_CID = {0xFA, 0x0B, 0xBC};
    private static final int VendorTypeValue = 0x0D;
    private boolean wiFiScanEnabled = true;
    private final OpenDroneIdDataManager dataManager;
    private LogWriter logger;
    private WifiManager wifiManager;
    Context context;
    private BroadcastReceiver scanReceiver;
    private boolean scanning;
    private long startedAtMicros;
    private long lastResultsAt;
    private String scanStatus = "Waiting";
    int scanSuccess;
    int scanFailed;
    final String startTime;
    CountDownTimer countDownTimer;
    boolean beaconScanDebugEnable;

    private static final String TAG = WiFiBeaconScanner.class.getSimpleName();

    public void unregisterReceiver() {
        if (scanReceiver != null) {
            context.unregisterReceiver(scanReceiver);
            scanReceiver = null;
        }
    }

    public void setLogger(LogWriter logger) {
        this.logger = logger;
    }

    @SuppressWarnings("deprecation")
    public WiFiBeaconScanner(Context context, OpenDroneIdDataManager dataManager, LogWriter logger) {
        this.dataManager = dataManager;
        this.logger = logger;

        this.startTime = getCurrTimeStr();

        if (!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI)) {
            Toast.makeText(context, "WiFi Scanning is not supported", Toast.LENGTH_LONG).show();
            wiFiScanEnabled = false;
            return;
        }

        this.context = context;
        beaconScanDebugEnable = false;

        wifiManager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifiManager == null) {
            wiFiScanEnabled = false;
            return;
        }
        if (!wifiManager.isWifiEnabled()) {
            Log.d(TAG, "Turning on Wi-Fi");
            wifiManager.setWifiEnabled(true);
        }
        IntentFilter filter = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);

        scanReceiver = new BroadcastReceiver() {
            @RequiresApi(api = Build.VERSION_CODES.M)
            @Override
            public void onReceive(Context context, Intent intent) {
                handleScanResults(intent);
            }
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(scanReceiver, filter);
        }
    }

    void processRemoteIdVendorIE(ScanResult scanResult, ByteBuffer buf) {
        if (buf == null || buf.remaining() < 5 + Constants.MAX_MESSAGE_SIZE)
            return;
        ByteBuffer data = buf.slice();
        for (int expected : DRI_CID) {
            if ((data.get() & 0xff) != expected)
                return;
        }
        if ((data.get() & 0xff) != VendorTypeValue)
            return;

        byte[] payload = new byte[data.remaining()];
        data.get(payload);
        LogMessageEntry entry = new LogMessageEntry();
        long timeNano = scanResult.timestamp * 1000;
        String transport = "Beacon";
        if (dataManager.receiveDataWiFiBeacon(payload, scanResult.BSSID, scanResult.level, timeNano,
                entry, transport) && logger != null)
            logger.logBeacon(entry.getMsgVersion(), timeNano, scanResult, payload, transport,
                    entry.getMessageLogEntry());
    }

    @RequiresApi(api = Build.VERSION_CODES.M)
    void handleScanResults(Intent intent) {
        if (!scanning)
            return;
        if (wifiManager == null) {
            Toast.makeText(context, "WiFi beacon scanner attach failed.", Toast.LENGTH_LONG).show();
            return;
        }
        boolean freshScanResult = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false);
        String action = intent.getAction();
        if (freshScanResult && WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(action)) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                scanStatus = "Location permission missing";
                Log.e(TAG, "handleScanResults: Missing location permission");
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (lastResultsAt != 0 && now - lastResultsAt < MIN_RESULTS_INTERVAL_MILLIS)
                return;
            List<ScanResult> wifiList;
            try {
                wifiList = wifiManager.getScanResults();
            } catch (SecurityException error) {
                scanStatus = "Permission denied";
                return;
            }
            lastResultsAt = now;
            for (ScanResult scanResult : wifiList) {
                if (scanResult == null || scanResult.timestamp < startedAtMicros)
                    continue;
                try {
                    handleResult(scanResult);
                } catch (NoSuchFieldException | IllegalAccessException | SecurityException e) {
                    scanStatus = "Beacon fields unavailable";
                    Log.e(TAG, "handleScanResults: reflection failed", e);
                }
            }
            startScan();
        }
    }

    void handleResult(ScanResult scanResult) throws NoSuchFieldException, IllegalAccessException {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // On earlier Android APIs, the information element field is hidden.
            // Use reflection to access it.
            //noinspection JavaReflectionMemberAccess
            Object value = ScanResult.class.getField("informationElements").get(scanResult);
            ScanResult.InformationElement[] elements = (ScanResult.InformationElement[]) value;
            if (elements == null)
                return;
            for (ScanResult.InformationElement element : elements) {
                if (element == null)
                    continue;
                Object valueId = element.getClass().getField("id").get(element);
                if (valueId == null)
                    continue;
                int id = (int) valueId;
                if (id == 221) {
                    Object valueBytes = element.getClass().getField("bytes").get(element);
                    if (valueBytes == null)
                        continue;
                    ByteBuffer buf = ByteBuffer.wrap(((byte[]) valueBytes)).asReadOnlyBuffer();
                    processRemoteIdVendorIE(scanResult, buf);
                }
            }
        } else {
            for (ScanResult.InformationElement element : scanResult.getInformationElements()) {
                if (element != null && element.getId() == 221) {
                    ByteBuffer buf = element.getBytes();
                    processRemoteIdVendorIE(scanResult, buf);
                }
            }
        }
    }

    @SuppressWarnings("deprecation")
    public void startScan() {
        if (!scanning || wifiManager == null || !wifiManager.isWifiEnabled())
            return;
        boolean ret;
        try {
            ret = wifiManager.startScan();
        } catch (SecurityException error) {
            scanStatus = "Permission denied";
            Log.w(TAG, "Could not request Wi-Fi scan", error);
            return;
        }
        if (!scanStatus.equals("Beacon fields unavailable"))
            scanStatus = ret ? "Scan requested" : "Scan rejected or throttled";
        if (ret) {
            scanSuccess++;
        } else {
            scanFailed++;
        }
        Log.d(TAG, "start_scan:" + ret);
        printScanStats(ret);
    }

    public void stopScan() {
        scanning = false;
        if (!wiFiScanEnabled) {
            return;
        }
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
        Log.d(TAG, "Stopping WiFi Beacon scanning");
    }

    // There are 2 ways to control WiFi scan:
    // Continuous scan: Calls startSCan() from scan completion callback
    // Periodic scan: countdown timer triggers startScan after expiry of the timer.
    // If phone is debug mode and scan throttling is off, scan is triggered from onReceive() callback.
    // But if scan throttling is turned on on the phone (default setting on the phone), then scan throttling kick in.
    // In case of throttling, startScan() fails. We need timer thread to periodically kick off scanning.
    public String getScanStatus() {
        if (wifiManager == null || !wiFiScanEnabled)
            return "Unavailable";
        if (!wifiManager.isWifiEnabled())
            return "Wi-Fi disabled";
        return scanStatus + (lastResultsAt == 0 ? ""
                : " · results " + (SystemClock.elapsedRealtime() - lastResultsAt) / 1000 + " s ago");
    }

    public void startCountDownTimer() {
        if (!wiFiScanEnabled || scanning)
            return;
        scanning = true;
        startedAtMicros = SystemClock.elapsedRealtimeNanos() / 1000;
        scanStatus = "Waiting";
        lastResultsAt = 0;
        countDownTimer = new CountDownTimer(Long.MAX_VALUE, ScanTimerInterval * 1000) {
            // This is called after every ScanTimerInterval sec.
            public void onTick(long millisUntilFinished) {
                startScan();
            }

            public void onFinish() {
            }
        }.start();
    }

    private String getCurrTimeStr() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault());
        return sdf.format(new Date());
    }

    private void printScanStats(boolean ret) {
        StringBuilder sb = new StringBuilder();
        sb.append("Started: ").append(startTime).append(" success: ").append(scanSuccess);
        sb.append(", failed: ").append(scanFailed).append(" curr-time: ");
        sb.append(getCurrTimeStr()).append(", curr-status: ").append(ret);

        Log.d(TAG, sb.toString());

        if (beaconScanDebugEnable) {
            Toast.makeText(context, sb, Toast.LENGTH_LONG).show();
        }
    }
}
