// Modified for the OpenDroneID Receiver customization. Validate complete received messages, bound active tracks, and notify monitoring after decoding.

/*
 * Copyright (C) 2019 Intel Corporation
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 */
package org.opendroneid.android.bluetooth;

import android.bluetooth.le.ScanResult;
import android.os.SystemClock;
import android.util.Log;

import org.opendroneid.android.Constants;
import org.opendroneid.android.data.AircraftObject;
import org.opendroneid.android.data.Connection;
import org.opendroneid.android.data.Identification;
import org.opendroneid.android.data.AuthenticationData;
import org.opendroneid.android.data.LocationData;
import org.opendroneid.android.data.SelfIdData;
import org.opendroneid.android.data.SystemData;
import org.opendroneid.android.data.OperatorIdData;
import org.opendroneid.android.log.LogMessageEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class OpenDroneIdDataManager {
    public final ConcurrentHashMap<Long, AircraftObject> aircraft = new ConcurrentHashMap<>();

    private static final int MAX_TRACKS = 256;
    private static final long TRACK_TIMEOUT_NANOS = 300_000_000_000L;
    private static final long WIFI_NAMESPACE = 1L << 48;
    private static final long NAN_NAMESPACE = 2L << 48;

    private static final String TAG = "OpenDroneIdDataManager";

    public android.location.Location receiverLocation;
    private boolean receiving;
    private long startedAtNanos;

    public void setReceiving(boolean receiving) {
        this.receiving = receiving;
        if (receiving)
            startedAtNanos = SystemClock.elapsedRealtimeNanos();
    }

    private final Callback callback;

    public static class Callback {
        public void onNewAircraft(AircraftObject object) {}
        public void onPacket(AircraftObject object, long timeNanos) {}
    }

    public OpenDroneIdDataManager(Callback callback) {
        this.callback = callback;
    }

    public ConcurrentHashMap<Long, AircraftObject> getAircraft() {
        return aircraft;
    }

    boolean receiveDataBluetooth(byte[] serviceData, ScanResult result, LogMessageEntry logMessageEntry,
                                 String transportType) {
        String address = result.getDevice().getAddress();
        long key = parseAddress(address);
        return key >= 0 && receiveFrame(serviceData, 2, result.getTimestampNanos(), address, key,
                result.getRssi(), logMessageEntry, transportType);
    }

    boolean receiveDataNaN(byte[] data, int peerHash, long timeNano, LogMessageEntry logMessageEntry,
                           String transportType) {
        long key = NAN_NAMESPACE | (peerHash & 0xffffffffL);
        return receiveFrame(data, 1, timeNano, "NaN ID: " + peerHash, key, 0, logMessageEntry, transportType);
    }

    boolean receiveDataWiFiBeacon(byte[] data, String address, int rssi, long timeNano,
                                  LogMessageEntry logMessageEntry, String transportType) {
        long mac = parseAddress(address);
        return mac >= 0 && receiveFrame(data, 1, timeNano, address, WIFI_NAMESPACE | mac,
                rssi, logMessageEntry, transportType);
    }

    private boolean receiveFrame(byte[] data, int offset, long timeNano, String address, long key,
                                 int rssi, LogMessageEntry entry, String transportType) {
        if (!receiving || timeNano < startedAtNanos)
            return false;
        OpenDroneIdParser.Message<?> message =
                OpenDroneIdParser.parseData(data, offset, timeNano, entry, receiverLocation);
        return message != null && receiveData(timeNano, address, key, rssi, message, entry, transportType);
    }

    static long parseAddress(String address) {
        if (address == null || address.length() != 17)
            return -1;
        long result = 0;
        for (int i = 0; i < address.length(); i++) {
            char c = address.charAt(i);
            if (i % 3 == 2) {
                if (c != ':')
                    return -1;
            } else {
                int digit = Character.digit(c, 16);
                if (digit < 0 || c > 127)
                    return -1;
                result = result * 16 + digit;
            }
        }
        return result;
    }

    public boolean expireAircraft(long nowNanos) {
        boolean expired = false;
        for (Map.Entry<Long, AircraftObject> entry : aircraft.entrySet()) {
            AircraftObject track = entry.getValue();
            if (nowNanos - track.getConnection().getTimestamp() >= TRACK_TIMEOUT_NANOS)
                expired |= aircraft.remove(entry.getKey(), track);
        }
        return expired;
    }

    @SuppressWarnings("unchecked")
    private boolean receiveData(long timeNano, String macAddress, long macAddressLong, int rssi,
                     OpenDroneIdParser.Message<?> message, LogMessageEntry logMessageEntry, String transportType) {

        // Scan and activity callbacks run on the main looper.
        // Preserve existing tracks when capacity is reached.
        AircraftObject acFound = aircraft.get(macAddressLong);
        boolean isNew = (acFound == null);
        if (isNew && aircraft.size() >= MAX_TRACKS)
            return false;
        if (!isNew) {
            long previousTimestamp = acFound.getConnection().getTimestamp();
            if (timeNano < previousTimestamp
                    || ("Beacon".equals(transportType) && timeNano == previousTimestamp))
                return false;
        }

        List<OpenDroneIdParser.Message<?>> messages = null;
        if (message.header.type == OpenDroneIdParser.Type.MESSAGE_PACK) {
            messages = decodePack((OpenDroneIdParser.Message<OpenDroneIdParser.MessagePack>) message,
                    timeNano, logMessageEntry);
            if (messages == null)
                return false;
        }
        AircraftObject ac = isNew ? createNewAircraft(macAddress, macAddressLong) : acFound;

        long currentTime = System.currentTimeMillis();
        ac.getConnection().msgDelta = currentTime - ac.getConnection().lastSeen;
        ac.getConnection().lastSeen = currentTime;
        ac.getConnection().rssi = rssi;
        ac.getConnection().transportType = transportType;
        ac.getConnection().setTimestamp(timeNano);
        ac.getConnection().setMsgVersion(message.header.version);
        ac.connection.setValue(ac.connection.getValue());

        if (messages == null) {
            handleMessages(ac, message);
        } else {
            for (OpenDroneIdParser.Message<?> decoded : messages)
                handleMessages(ac, decoded);
        }

        if (isNew) {
            aircraft.put(macAddressLong, ac);
            callback.onNewAircraft(ac);
        }
        callback.onPacket(ac, timeNano);

        // Restore the msgVersion in case the messages embedded in the pack had a different value
        logMessageEntry.setMsgVersion(ac.getConnection().getMsgVersion());
        return true;
    }

    @SuppressWarnings("unchecked")
    private void handleMessages(AircraftObject ac, OpenDroneIdParser.Message<?> message) {
        switch (message.header.type) {
            case BASIC_ID -> handleBasicId(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.BasicId>) message);
            case LOCATION -> handleLocation(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.Location>) message);
            case AUTH -> handleAuthentication(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.Authentication>) message);
            case SELFID -> handleSelfID(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.SelfID>) message);
            case SYSTEM -> handleSystem(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.SystemMsg>) message);
            case OPERATOR_ID -> handleOperatorID(ac, (OpenDroneIdParser.Message<OpenDroneIdParser.OperatorID>) message);
            default -> {}
        }
    }

    private AircraftObject createNewAircraft(String macAddress, long macAddressLong) {
        AircraftObject ac = new AircraftObject(macAddressLong);
        Connection connection = new Connection();
        connection.firstSeen = System.currentTimeMillis();
        connection.macAddress = macAddress;
        ac.connection.setValue(connection);

        ac.identification1.setValue(new Identification());
        ac.identification2.setValue(new Identification());
        ac.location.setValue(new LocationData());
        ac.authentication.setValue(new AuthenticationData());
        ac.selfid.setValue(new SelfIdData());
        ac.system.setValue(new SystemData());
        ac.operatorid.setValue(new OperatorIdData());
        return ac;
    }

    private void handleBasicId(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.BasicId> message) {
        OpenDroneIdParser.BasicId raw = message.payload;
        Identification data = new Identification();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setUaType(raw.uaType);
        data.setIdType(raw.idType);
        data.setUasId(raw.uasId);

        // This implementation can receive up-to two different types of Basic ID messages
        // Find a free slot to store the current message in or overwrite old data of same type
        Identification id1 = ac.identification1.getValue();
        Identification id2 = ac.identification2.getValue();
        if (id1 == null || id2 == null)
            return;
        Identification.IdTypeEnum type1 = id1.getIdType();
        Identification.IdTypeEnum type2 = id2.getIdType();
        if (type1 == Identification.IdTypeEnum.None || type1 == data.getIdType()) {
            ac.identification1.setValue(data);
        } else {
            if (type2 == Identification.IdTypeEnum.None || type2 == data.getIdType()) {
                ac.identification2.setValue(data);
            } else {
                Log.i(TAG, "Discarded Basic ID message of type: " + data.getIdType().toString() +
                        ". Already have " + type1.toString() + " and " + type2.toString());
            }
        }
    }

    private void handleLocation(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.Location> message) {
        OpenDroneIdParser.Location raw = message.payload;
        LocationData data = new LocationData();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setStatus(raw.status);
        data.setHeightType(raw.heightType);
        data.setDirection(raw.getDirection());
        data.setSpeedHorizontal(raw.getSpeedHori());
        data.setSpeedVertical(raw.getSpeedVert());
        data.setLatitude(raw.getLatitude());
        data.setLongitude(raw.getLongitude());
        data.setAltitudePressure(raw.getAltitudePressure());
        data.setAltitudeGeodetic(raw.getAltitudeGeodetic());
        data.setHeight(raw.getHeight());
        data.setHorizontalAccuracy(raw.horizontalAccuracy);
        data.setVerticalAccuracy(raw.verticalAccuracy);
        data.setBaroAccuracy(raw.baroAccuracy);
        data.setSpeedAccuracy(raw.speedAccuracy);
        data.setLocationTimestamp(raw.timestamp);
        data.setTimeAccuracy(raw.getTimeAccuracy());
        data.setDistance(raw.distance);
        ac.location.setValue(data);
    }

    private void handleAuthentication(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.Authentication> message) {
        OpenDroneIdParser.Authentication raw = message.payload;
        AuthenticationData data = new AuthenticationData();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setAuthType(raw.authType);
        data.setAuthDataPage(raw.authDataPage);
        if (raw.authDataPage == 0) {
            data.setAuthLastPageIndex(raw.authLastPageIndex);
            data.setAuthLength(raw.authLength);
            data.setAuthTimestamp(raw.authTimestamp);
        }
        data.setAuthData(raw.authData);
        ac.authentication.setValue(ac.combineAuthentication(data));
    }

    private void handleSelfID(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.SelfID> message) {
        OpenDroneIdParser.SelfID raw = message.payload;
        SelfIdData data = new SelfIdData();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setDescriptionType(raw.descriptionType);
        data.setOperationDescription(raw.operationDescription);
        ac.selfid.setValue(data);
    }

    private void handleSystem(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.SystemMsg> message) {
        OpenDroneIdParser.SystemMsg raw = message.payload;
        SystemData data = new SystemData();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setOperatorLocationType(raw.operatorLocationType);
        data.setClassificationType(raw.classificationType);
        data.setOperatorLatitude(raw.getLatitude());
        data.setOperatorLongitude(raw.getLongitude());
        data.setAreaCount(raw.areaCount);
        data.setAreaRadius(raw.getAreaRadius());
        data.setAreaCeiling(raw.getAreaCeiling());
        data.setAreaFloor(raw.getAreaFloor());
        data.setCategory(raw.category);
        data.setClassValue(raw.classValue);
        data.setOperatorAltitudeGeo(raw.getOperatorAltitudeGeo());
        data.setSystemTimestamp(raw.systemTimestamp);
        ac.system.setValue(data);
    }

    private void handleOperatorID(AircraftObject ac, OpenDroneIdParser.Message<OpenDroneIdParser.OperatorID> message) {
        OpenDroneIdParser.OperatorID raw = message.payload;
        OperatorIdData data = new OperatorIdData();
        data.setMsgCounter(message.msgCounter);
        data.setTimestamp(message.timestamp);

        data.setOperatorIdType(raw.operatorIdType);
        data.setOperatorId(raw.operatorId);
        ac.operatorid.setValue(data);
    }

    private List<OpenDroneIdParser.Message<?>> decodePack(
            OpenDroneIdParser.Message<OpenDroneIdParser.MessagePack> message,
            long timestamp, LogMessageEntry logMessageEntry) {
        OpenDroneIdParser.MessagePack pack = message.payload;
        List<OpenDroneIdParser.Message<?>> decoded = new ArrayList<>(pack.messagesInPack);
        for (int i = 0; i < pack.messagesInPack; i++) {
            int offset = i * pack.messageSize;
            if (((pack.messages[offset] & 0xff) >>> 4) == OpenDroneIdParser.Type.MESSAGE_PACK.id)
                return null;
            OpenDroneIdParser.Message<?> subMessage = OpenDroneIdParser.parseMessage(
                    pack.messages, offset, timestamp, logMessageEntry, receiverLocation, message.msgCounter);
            if (subMessage == null)
                return null;
            decoded.add(subMessage);
        }
        return decoded;
    }
}
