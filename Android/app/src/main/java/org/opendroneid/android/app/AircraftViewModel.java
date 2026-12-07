// Modified for the OpenDroneID Receiver customization. Coordinate scanner lifecycle, monitoring state, and aircraft packet callbacks.

/*
 * Copyright (C) 2019 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.app;

import android.app.Application;
import android.os.Build;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.AndroidViewModel;

import org.opendroneid.android.bluetooth.BluetoothScanner;
import org.opendroneid.android.bluetooth.OpenDroneIdDataManager;
import org.opendroneid.android.bluetooth.WiFiBeaconScanner;
import org.opendroneid.android.bluetooth.WiFiNaNScanner;
import org.opendroneid.android.data.AircraftObject;
import org.opendroneid.android.log.LogWriter;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class AircraftViewModel extends AndroidViewModel {
    private final MutableLiveData<Set<AircraftObject>> aircraft = new MutableLiveData<>();
    private final MutableLiveData<AircraftObject> selected = new MutableLiveData<>();

    final OpenDroneIdDataManager dataManager;
    BluetoothScanner btScanner;
    WiFiNaNScanner wiFiNaNScanner;
    WiFiBeaconScanner wiFiBeaconScanner;
    File loggerFile;
    LogWriter logger;
    private boolean receiving;
    final MonitoringSession monitoring;

    public AircraftViewModel(Application application) {
        super(application);
        monitoring = new MonitoringSession(application);
        dataManager = new OpenDroneIdDataManager(new OpenDroneIdDataManager.Callback() {
            @Override
            public void onNewAircraft(AircraftObject object) {
                setAllAircraft(dataManager.getAircraft());
            }

            @Override
            public void onPacket(AircraftObject object, long timeNanos) {
                monitoring.receive(object, timeNanos);
            }
        });
        Set<AircraftObject> list = new HashSet<>();
        aircraft.postValue(list);
    }

    void startReception() {
        if (receiving || !monitoring.enabled() || wiFiBeaconScanner == null)
            return;

        receiving = true;
        monitoring.start();
        dataManager.setReceiving(true);
        Log.i("ReceiverMonitoring", "Scanners starting");
        btScanner.startScan();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && wiFiNaNScanner != null)
            wiFiNaNScanner.startScan();
        wiFiBeaconScanner.startCountDownTimer();
    }

    void stopReception() {
        if (!receiving)
            return;

        receiving = false;
        dataManager.setReceiving(false);
        monitoring.pause();
        Log.i("ReceiverMonitoring", "Scanners stopping");
        btScanner.stopScan();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && wiFiNaNScanner != null)
            wiFiNaNScanner.stopScan();
        wiFiBeaconScanner.stopScan();
    }

    @Override
    protected void onCleared() {
        stopReception();
        if (wiFiNaNScanner != null)
            wiFiNaNScanner.unregisterReceiver();
        if (wiFiBeaconScanner != null)
            wiFiBeaconScanner.unregisterReceiver();
        if (logger != null)
            logger.close();
        monitoring.close();
        super.onCleared();
    }

    boolean isReceiving() {
        return receiving;
    }

    String scannerStatus() {
        if (!receiving)
            return "Scanners stopped";
        return "Bluetooth LE: " + btScanner.getScanStatus()
                + "\nWi-Fi Beacon: " + wiFiBeaconScanner.getScanStatus()
                + "\nWi-Fi Aware: " + (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || wiFiNaNScanner == null
                        ? "Unsupported" : wiFiNaNScanner.getScanStatus());
    }

    void setActiveAircraft(AircraftObject object) {
        selected.postValue(object);
    }

    LiveData<AircraftObject> getActiveAircraft() {
        return selected;
    }

    void setAllAircraft(ConcurrentHashMap<Long, AircraftObject> objects) {
        aircraft.postValue(new HashSet<>(objects.values()));
    }

    LiveData<Set<AircraftObject>> getAllAircraft() {
        return aircraft;
    }

}
