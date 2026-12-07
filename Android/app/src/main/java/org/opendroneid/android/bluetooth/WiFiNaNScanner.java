// Modified for the OpenDroneID Receiver customization. Manage Wi-Fi Aware subscription lifecycle, validate frames, and omit packet data from logcat.

/*
 * Copyright (C) 2020 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.bluetooth;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.wifi.aware.AttachCallback;
import android.net.wifi.aware.DiscoverySessionCallback;
import android.net.wifi.aware.PeerHandle;
import android.net.wifi.aware.SubscribeConfig;
import android.net.wifi.aware.SubscribeDiscoverySession;
import android.net.wifi.aware.WifiAwareManager;
import android.net.wifi.aware.WifiAwareSession;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.core.app.ActivityCompat;

import org.opendroneid.android.log.LogMessageEntry;
import org.opendroneid.android.log.LogWriter;

import java.util.List;

public class WiFiNaNScanner {

    private final OpenDroneIdDataManager dataManager;
    private LogWriter logger;
    private boolean wifiAwareSupported = false;
    private WifiAwareManager wifiAwareManager;
    private WifiAwareSession wifiAwareSession;
    private boolean scanning;
    private int generation;
    private String scanStatus = "Waiting";

    @RequiresApi(Build.VERSION_CODES.O)
    public String getScanStatus() {
        return wifiAwareManager == null || !wifiAwareManager.isAvailable()
                ? "Unavailable" : scanStatus;
    }
    Context context;
    private BroadcastReceiver scanReceiver;
    private static final String TAG = WiFiNaNScanner.class.getSimpleName();

    public void unregisterReceiver() {
        if (scanReceiver != null) {
            context.unregisterReceiver(scanReceiver);
            scanReceiver = null;
        }
    }

    public void setLogger(LogWriter logger) {
        this.logger = logger;
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    public WiFiNaNScanner(Context context, OpenDroneIdDataManager dataManager, LogWriter logger) {
        this.dataManager = dataManager;
        this.logger = logger;

        if (!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)) {
            Log.i(TAG, "WiFi Aware is not supported.");
            return;
        }
        wifiAwareSupported = true;
        this.context = context;

        wifiAwareManager = (WifiAwareManager) context.getSystemService(Context.WIFI_AWARE_SERVICE);
        if (wifiAwareManager != null && !wifiAwareManager.isAvailable()) {
            Toast.makeText(context, "WiFi Aware is currently not available", Toast.LENGTH_LONG).show();
        }

        IntentFilter filter = new IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED);
        scanReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (wifiAwareManager != null && wifiAwareManager.isAvailable()) {
                    Log.i(TAG, "WiFi Aware became available.");
                    if (scanning)
                        attach();
                } else {
                    closeSession();
                }
            }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(scanReceiver, filter);
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private AttachCallback attachCallback(int attempt) {
        return new AttachCallback() {
            @Override
            public void onAttached(WifiAwareSession session) {
                if (!scanning || attempt != generation) {
                    session.close();
                    return;
                }

                wifiAwareSession = session;
                SubscribeConfig config = new SubscribeConfig.Builder()
                        .setServiceName("org.opendroneid.remoteid")
                        .build();

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ActivityCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                        scanStatus = "Nearby Wi-Fi permission missing";
                        Log.e(TAG, "onAttached: Missing NEARBY_WIFI_DEVICES permission");
                        return;
                    }
                }
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    scanStatus = "Location permission missing";
                    Log.e(TAG, "onAttached: Missing ACCESS_FINE_LOCATION permission");
                    return;
                }
                wifiAwareSession.subscribe(config, new DiscoverySessionCallback() {
                    @Override
                    public void onSubscribeStarted(@NonNull SubscribeDiscoverySession session) {
                        if (!scanning || attempt != generation) {
                            session.close();
                            return;
                        }
                        scanStatus = "Subscribed";
                        Log.i(TAG, "onSubscribeStarted");
                    }

                    @Override
                    public void onSessionConfigFailed() {
                        if (attempt == generation)
                            scanStatus = "Subscription failed";
                    }

                    @Override
                    public void onSessionTerminated() {
                        if (attempt == generation)
                            scanStatus = "Subscription ended";
                    }

                    @Override
                    public void onServiceDiscovered(PeerHandle peerHandle, byte[] serviceSpecificInfo, List<byte[]> matchFilter) {
                        if (!scanning || attempt != generation)
                            return;

                        String transportType = "NAN";
                        LogMessageEntry logMessageEntry = new LogMessageEntry();
                        long timeNano = SystemClock.elapsedRealtimeNanos();
                        if (peerHandle != null && dataManager.receiveDataNaN(serviceSpecificInfo,
                                peerHandle.hashCode(), timeNano, logMessageEntry, transportType)
                                && logger != null)
                            logger.logNaN(logMessageEntry.getMsgVersion(), timeNano, peerHandle.hashCode(),
                                    serviceSpecificInfo, transportType, logMessageEntry.getMessageLogEntry());
                    }
                }, null);
            }

            @Override
            public void onAttachFailed() {
                if (attempt == generation)
                    scanStatus = "Attach failed";
            }
        };
    }

    @RequiresApi(Build.VERSION_CODES.O)
    public void startScan() {
        if (!wifiAwareSupported || scanning)
            return;
        scanning = true;
        attach();
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private void attach() {
        if (wifiAwareManager == null || !wifiAwareManager.isAvailable()
                || wifiAwareSession != null || scanStatus.equals("Attaching"))
            return;
        scanStatus = "Attaching";
        try {
            wifiAwareManager.attach(attachCallback(++generation), null);
        } catch (SecurityException error) {
            scanStatus = "Permission denied";
            Log.w(TAG, "Could not attach to Wi-Fi Aware", error);
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    public void stopScan() {
        scanning = false;
        closeSession();
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private void closeSession() {
        generation++;
        scanStatus = "Waiting";
        if (wifiAwareSession != null) {
            wifiAwareSession.close();
            wifiAwareSession = null;
        }
    }
}
