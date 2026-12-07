// Modified for the OpenDroneID Receiver customization. Bound optional capture work and coordinate CSV and RIDF stream ownership.

/*
 * Copyright (C) 2019 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.log;

import android.bluetooth.le.ScanResult;
import android.text.TextUtils;
import android.util.Log;

import org.opendroneid.android.Constants;
import org.opendroneid.android.bluetooth.OpenDroneIdParser;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

public class LogWriter {
    private static final String TAG = "LogWriter";
    private static final int QUEUE_CAPACITY = 256;
    private static final long MAX_CAPTURE_BYTES = 32L * 1024 * 1024;
    private final ArrayBlockingQueue<Capture> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final boolean captureRidf;
    private volatile boolean accepting = true;
    private static int session;

    public static void bumpSession() {
        session++;
    }

    public LogWriter(File file, boolean captureRidf) {
        this.captureRidf = captureRidf;
        new Thread(() -> writeCapture(file), "remote-id-capture").start();
    }

    public boolean isAccepting() {
        return accepting;
    }

    public void close() {
        // The worker drains the bounded queue, then closes both streams.
        accepting = false;
    }

    private void writeCapture(File file) {
        RidfWriter ridf = null;
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            if (captureRidf)
                ridf = openRidf(file);
            writeHeader(writer);
            long bytes = 0;
            long lastFlush = android.os.SystemClock.elapsedRealtime();
            while (accepting || !queue.isEmpty()) {
                Capture capture = queue.poll(250, TimeUnit.MILLISECONDS);
                if (capture != null) {
                    String line = capture.entry.toString();
                    long csvBytes = line.getBytes(StandardCharsets.UTF_8).length + 1L;
                    int ridfBytes = ridf == null || capture.payload == null ? 0 : 36 + capture.payload.length;
                    if (bytes + csvBytes + ridfBytes > MAX_CAPTURE_BYTES) {
                        Log.w(TAG, "Packet capture size limit reached");
                        break;
                    }
                    writer.write(line);
                    writer.write('\n');
                    bytes += csvBytes + ridfBytes;
                    if (ridfBytes != 0) {
                        try {
                            ridf.log(capture.transport, capture.entry.timestamp, capture.rssi,
                                    capture.address, capture.payload);
                        } catch (IOException error) {
                            Log.e(TAG, "RIDF capture disabled after write failure", error);
                            ridf.close();
                            ridf = null;
                        }
                    }
                }
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastFlush >= 1000) {
                    writer.flush();
                    if (ridf != null) {
                        try {
                            ridf.flush();
                        } catch (IOException error) {
                            Log.e(TAG, "RIDF capture disabled after flush failure", error);
                            ridf.close();
                            ridf = null;
                        }
                    }
                    lastFlush = now;
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException error) {
            Log.e(TAG, "Packet capture stopped after file error", error);
        } finally {
            accepting = false;
            queue.clear();
            if (ridf != null)
                ridf.close();
        }
    }

    private RidfWriter openRidf(File file) {
        String path = file.getPath();
        if (path.endsWith(".csv"))
            path = path.substring(0, path.length() - 4);
        try {
            return new RidfWriter(new File(path + ".ridf"));
        } catch (IOException error) {
            Log.e(TAG, "Optional RIDF capture could not be opened", error);
            return null;
        }
    }

    private void writeHeader(BufferedWriter writer) throws IOException {
        writer.write(TextUtils.join(",", LogEntry.HEADER));
        writer.write("," + OpenDroneIdParser.BasicId.csvHeader());
        writer.write(OpenDroneIdParser.BasicId.csvHeader());
        writer.write(OpenDroneIdParser.Location.csvHeader());
        writer.write(OpenDroneIdParser.SelfID.csvHeader());
        writer.write(OpenDroneIdParser.SystemMsg.csvHeader());
        writer.write(OpenDroneIdParser.OperatorID.csvHeader());
        for (int i = 0; i < Constants.MAX_AUTH_DATA_PAGES; i++)
            writer.write(OpenDroneIdParser.Authentication.csvHeader());
        writer.newLine();
    }

    public void logBluetooth(int msgVersion, ScanResult result, String transportType,
                             StringBuilder csvLog, byte[] serviceData) {
        int transport = "BT5".equals(transportType) ? RidfWriter.TRANSPORT_BT5 : RidfWriter.TRANSPORT_BT4;
        byte[] raw = result.getScanRecord() == null ? null : result.getScanRecord().getBytes();
        record(msgVersion, result.getTimestampNanos(), result.getDevice().getAddress(),
                result.getRssi(), raw, transportType, csvLog, transport, serviceData, 2);
    }

    public void logNaN(int msgVersion, long timeNano, int peerHash, byte[] data,
                       String transportType, StringBuilder csvLog) {
        record(msgVersion, timeNano, "NaN ID: " + peerHash, null, data, transportType,
                csvLog, RidfWriter.TRANSPORT_WIFI_NAN, data, 1);
    }

    public void logBeacon(int msgVersion, long timeNano, android.net.wifi.ScanResult scanResult,
                          byte[] data, String transportType, StringBuilder csvLog) {
        record(msgVersion, timeNano, scanResult.BSSID, scanResult.level, data, transportType,
                csvLog, RidfWriter.TRANSPORT_WIFI_BEACON, data, 1);
    }

    private void record(int version, long timestamp, String address, Integer rssi, byte[] raw,
                        String transportName, StringBuilder csv, int transport, byte[] frame, int offset) {
        if (!accepting || raw == null || raw.length > 2048 || csv == null || queue.remainingCapacity() == 0)
            return;
        LogEntry entry = new LogEntry();
        entry.session = session;
        entry.timestamp = timestamp;
        entry.transportType = transportName;
        entry.macAddress = address;
        entry.msgVersion = version;
        entry.rssi = rssi == null ? 0 : rssi;
        entry.data = raw;
        entry.csvLog = csv;
        byte[] payload = captureRidf ? RidfWriter.odidPayload(frame, offset) : null;
        queue.offer(new Capture(entry, transport, rssi, payload == null ? null : RidfWriter.parseMac(address), payload));
    }

    private static final class Capture {
        final LogEntry entry;
        final int transport;
        final Integer rssi;
        final byte[] address;
        final byte[] payload;

        Capture(LogEntry entry, int transport, Integer rssi, byte[] address, byte[] payload) {
            this.entry = entry;
            this.transport = transport;
            this.rssi = rssi;
            this.address = address;
            this.payload = payload;
        }
    }
}
