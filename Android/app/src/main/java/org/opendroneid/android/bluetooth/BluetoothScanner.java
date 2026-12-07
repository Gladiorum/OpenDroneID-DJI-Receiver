// Modified for the OpenDroneID Receiver customization. Read the Remote ID service payload, report scan availability, and omit packet data from logcat.

/*
 * Copyright (C) 2019 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.bluetooth;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelUuid;
import android.util.Log;

import androidx.core.app.ActivityCompat;

import org.opendroneid.android.log.LogMessageEntry;
import org.opendroneid.android.log.LogWriter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class BluetoothScanner {
    private static final String TAG = "BluetoothManager";

    private final OpenDroneIdDataManager dataManager;
    private LogWriter logger;
    private BluetoothAdapter bluetoothAdapter;
    private BluetoothLeScanner bluetoothLeScanner;
    private final Context context;

    public BluetoothScanner(Context context, OpenDroneIdDataManager dataManager) {
        this.context = context;
        this.dataManager = dataManager;

        Object object = context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (object == null)
            return;
        bluetoothAdapter = ((android.bluetooth.BluetoothManager) object).getAdapter();
    }

    public void setLogger(LogWriter logger) {
        this.logger = logger;
    }

    public BluetoothAdapter getBluetoothAdapter() {
        return bluetoothAdapter;
    }

    private final ScanCallback scanCallback = new ScanCallback() {

        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null)
                return;
            ScanRecord scanRecord = result.getScanRecord();
            if (scanRecord == null)
                return;
            byte[] serviceData = scanRecord.getServiceData(SERVICE_DATA_UUID);
            if (serviceData == null || serviceData.length < 2
                    || serviceData[0] != OPEN_DRONE_ID_AD_CODE[0])
                return;

            String transportType;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bluetoothAdapter.isLeCodedPhySupported() &&
                    result.getPrimaryPhy() == BluetoothDevice.PHY_LE_CODED) {
                transportType = "BT5";
            } else {
                transportType = "BT4";
            }

            LogMessageEntry logMessageEntry = new LogMessageEntry();
            if (dataManager.receiveDataBluetooth(serviceData, result, logMessageEntry, transportType)
                    && logger != null)
                logger.logBluetooth(logMessageEntry.getMsgVersion(), result, transportType,
                        logMessageEntry.getMessageLogEntry(), serviceData);
        }

        @Override
        public void onScanFailed(int errorCode) {
            scanStatus = "Failed (" + errorCode + ")";
            Log.e(TAG, "onScanFailed: errorCode is " + errorCode);
        }
    };

    /* OpenDroneID Bluetooth beacons identify themselves by setting the GAP AD Type to
     * "Service Data - 16-bit UUID" and the value to 0xFFFA for ASTM International, ASTM Remote ID.
     * https://www.bluetooth.com/specifications/assigned-numbers/ -> "Generic Access Profile"
     * https://www.bluetooth.com/specifications/assigned-numbers/ -> "16-bit UUIDs"
     * Vol 3, Part B, Section 2.5.1 of the Bluetooth 5.1 Core Specification
     * The AD Application Code is set to 0x0D = Open Drone ID.
     */
    private static final UUID SERVICE_UUID = UUID.fromString("0000fffa-0000-1000-8000-00805f9b34fb");
    private static final ParcelUuid SERVICE_DATA_UUID = new ParcelUuid(SERVICE_UUID);
    private static final byte[] OPEN_DRONE_ID_AD_CODE = new byte[]{(byte) 0x0D};

    private String scanStatus = "Stopped";

    public String getScanStatus() {
        return bluetoothAdapter == null || !bluetoothAdapter.isEnabled()
                ? "Unavailable" : scanStatus;
    }

    public void startScan() {
        if (bluetoothAdapter == null)
            return;

        Log.d(TAG, ">>>> startScan");
        try {
            bluetoothLeScanner = bluetoothAdapter.getBluetoothLeScanner();
        } catch (SecurityException error) {
            scanStatus = "Permission missing";
            return;
        }

        ScanFilter.Builder builder = new ScanFilter.Builder();
        builder.setServiceData(SERVICE_DATA_UUID, OPEN_DRONE_ID_AD_CODE);
        List<ScanFilter> scanFilters = new ArrayList<>();
        scanFilters.add(builder.build());

        ScanSettings scanSettings;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                bluetoothAdapter.isLeCodedPhySupported() &&
                bluetoothAdapter.isLeExtendedAdvertisingSupported()) {
            Log.d(TAG, "startScan: Enable scanning also for devices advertising on an LE Coded PHY S2 or S8");
            scanSettings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setLegacy(false)
                    .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                    .build();
        } else {
            scanSettings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
        }

        if (bluetoothLeScanner != null && bluetoothAdapter.isEnabled()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                    scanStatus = "Permission missing";
                    Log.e(TAG, "startScan: Did not get BLUETOOTH_SCAN permission");
                    return;
                }
            }
            Log.d(TAG, "startScan: Calling bluetoothLeScanner.startScan");
            scanStatus = "Scan requested";
            try {
                bluetoothLeScanner.startScan(scanFilters, scanSettings, scanCallback);
            } catch (IllegalStateException | SecurityException error) {
                scanStatus = "Start failed";
                Log.w(TAG, "Could not start Bluetooth scan", error);
            }
        } else {
            Log.e(TAG, "startScan: Bluetooth not available");
        }
    }

    public void stopScan() {
        scanStatus = "Stopped";
        if (bluetoothLeScanner != null && bluetoothAdapter.isEnabled()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "stopScan: Did not get BLUETOOTH_SCAN permission");
                    return;
                }
            }
            try {
                bluetoothLeScanner.stopScan(scanCallback);
            } catch (IllegalStateException | SecurityException error) {
                Log.w(TAG, "Bluetooth scan already unavailable", error);
            }
        } else {
            Log.d(TAG, "stopScan: Bluetooth not available");
        }
    }
}
