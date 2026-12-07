// SPDX-License-Identifier: Apache-2.0

package org.opendroneid.android.app;

import android.app.Application;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.opendroneid.android.R;
import org.opendroneid.android.data.AircraftObject;
import org.opendroneid.android.data.Identification;
import org.opendroneid.android.log.CsvText;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class MonitoringSession {
    private static final String TAG = "MonitoringSession";
    private static final int MAX_SESSION_IDENTITIES = 4096;
    private static final int MAX_HISTORY_ROWS = 20_000;
    private static final int MAX_PENDING_ALERTS = 4;
    private static final long ALERT_INTERVAL_MILLIS = 1250;
    private static final long MAX_SOUND_MILLIS = 5000;
    private final Application application;
    private final History history;
    private final ThreadPoolExecutor storage;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Long> lastSeen = new HashMap<>();
    final SharedPreferences preferences;
    private final ArrayDeque<Integer> pendingAlerts = new ArrayDeque<>();
    private MediaPlayer player;
    private long nextAlertAt;
    private final Runnable nextAlert = this::playNextAlert;
    private final Runnable soundTimeout = () -> soundFinished(player);
    private int persistedRows = -1; // Accessed only by the storage worker.
    private boolean historyFull;
    private boolean sessionFull;
    private long activeSince;
    private long accumulated;
    private long lastPacket;
    private boolean storageError;

    MonitoringSession(Application application) {
        this.application = application;
        preferences = application.getSharedPreferences("standalone_monitoring", 0);
        history = new History(application);
        storage = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(128)) {
            @Override
            protected void terminated() {
                history.close();
            }
        };
    }

    boolean enabled() {
        return preferences.getBoolean("enabled", true);
    }

    void setEnabled(boolean enabled) {
        preferences.edit().putBoolean("enabled", enabled).apply();
        if (!enabled) {
            lastSeen.clear();
            accumulated = 0;
            lastPacket = 0;
            sessionFull = false;
        }
    }

    void start() {
        if (activeSince == 0)
            activeSince = SystemClock.elapsedRealtime();
    }

    void pause() {
        if (activeSince != 0)
            accumulated += SystemClock.elapsedRealtime() - activeSince;
        activeSince = 0;
        pendingAlerts.clear();
        main.removeCallbacks(nextAlert);
        stopSound();
    }

    int uniqueCount() {
        return lastSeen.size();
    }

    long uptimeSeconds() {
        long current = activeSince == 0 ? 0 : SystemClock.elapsedRealtime() - activeSince;
        return (accumulated + current) / 1000;
    }

    String packetStatus() {
        return lastPacket == 0 ? "None this session"
                : (SystemClock.elapsedRealtime() - lastPacket) / 1000 + " s ago";
    }

    boolean hasStorageError() {
        return storageError;
    }

    String limitStatus() {
        return (sessionFull ? "\nUnique aircraft counter limit reached" : "")
                + (historyFull ? "\nDetection history capacity reached" : "");
    }

    private boolean submit(Runnable task) {
        try {
            storage.execute(task);
            return true;
        } catch (RejectedExecutionException rejected) {
            return false;
        }
    }

    void receive(AircraftObject aircraft, long packetTimeNanos) {
        if (activeSince == 0 || packetTimeNanos / 1_000_000 < activeSince)
            return;

        long now = SystemClock.elapsedRealtime();
        lastPacket = now;
        Identification id = preferredId(aircraft.identification1.getValue(),
                aircraft.identification2.getValue());
        if (id == null)
            return;
        String value = id.getUasIdAsString().trim();
        if (value.isEmpty() || value.equals("Invalid ID String")
                || value.matches("0x0+"))
            return;

        String type = id.getIdType().name();
        String key = type + ":" + value;
        Long previous = lastSeen.get(key);
        if (previous == null && lastSeen.size() >= MAX_SESSION_IDENTITIES) {
            sessionFull = true;
            return;
        }
        lastSeen.put(key, now);
        long timeout = preferences.getInt("timeout", 60) * 1000L;
        if (previous != null && now - previous < timeout)
            return;

        long timestamp = System.currentTimeMillis();
        String transport = aircraft.getConnection().transportType;
        boolean queued = submit(() -> {
            try {
                SQLiteDatabase database = history.getWritableDatabase();
                if (persistedRows < 0)
                    persistedRows = (int) Math.min(MAX_HISTORY_ROWS,
                            DatabaseUtils.queryNumEntries(database, "detections"));
                if (persistedRows >= MAX_HISTORY_ROWS) {
                    if (persistedRows == MAX_HISTORY_ROWS) {
                        persistedRows++;
                        main.post(() -> historyFull = true);
                    }
                    return;
                }
                ContentValues values = new ContentValues();
                values.put("detected_at_ms", timestamp);
                values.put("id_type", type);
                values.put("aircraft_id", value);
                values.put("transport", transport);
                database.insertOrThrow("detections", null, values);
                persistedRows++;
            } catch (RuntimeException error) {
                Log.e(TAG, "Could not save detection", error);
                main.post(() -> storageError = true);
            }
        });
        if (!queued)
            storageError = true;
        if (pendingAlerts.size() < MAX_PENDING_ALERTS && preferences.getBoolean("alerts", true)
                && preferences.getInt("volume", 70) > 0) {
            pendingAlerts.addLast(preferences.getInt("sound", 0));
            playNextAlert();
        }
    }

    private Identification preferredId(Identification first, Identification second) {
        if (first == null || first.getIdType() == Identification.IdTypeEnum.None)
            return second == null || second.getIdType() == Identification.IdTypeEnum.None ? null : second;
        if (second != null && second.getIdType() != Identification.IdTypeEnum.None
                && second.getIdType().ordinal() < first.getIdType().ordinal())
            return second;
        return first;
    }

    void play(int sound, int volume) {
        stopSound();
        if (volume == 0)
            return;
        int[] sounds = {R.raw.monitor_bell, R.raw.monitor_ding, R.raw.monitor_chime};
        if (sound < 0 || sound > sounds.length)
            return;
        Uri uri = sound == sounds.length
                ? RingtoneManager.getActualDefaultRingtoneUri(application, RingtoneManager.TYPE_NOTIFICATION)
                : Uri.parse("android.resource://" + application.getPackageName() + "/" + sounds[sound]);
        if (uri == null)
            return;
        MediaPlayer candidate = new MediaPlayer();
        try {
            candidate.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            candidate.setDataSource(application, uri);
            candidate.setVolume(volume / 100f, volume / 100f);
            candidate.setOnPreparedListener(prepared -> {
                if (player != prepared)
                    return;
                try {
                    prepared.start();
                } catch (IllegalStateException error) {
                    soundFinished(prepared);
                }
            });
            candidate.setOnCompletionListener(this::soundFinished);
            candidate.setOnErrorListener((failed, what, extra) -> {
                soundFinished(failed);
                return true;
            });
            player = candidate;
            candidate.prepareAsync();
            main.postDelayed(soundTimeout, MAX_SOUND_MILLIS);
        } catch (IOException | RuntimeException error) {
            player = null;
            candidate.release();
            Log.w(TAG, "Could not play monitoring sound", error);
        }
    }

    private void playNextAlert() {
        if (player != null || pendingAlerts.isEmpty())
            return;
        main.removeCallbacks(nextAlert);
        long delay = nextAlertAt - SystemClock.elapsedRealtime();
        if (delay > 0) {
            main.postDelayed(nextAlert, delay);
            return;
        }
        nextAlertAt = SystemClock.elapsedRealtime() + ALERT_INTERVAL_MILLIS;
        play(pendingAlerts.removeFirst(), preferences.getInt("volume", 70));
        if (player == null && !pendingAlerts.isEmpty())
            main.postDelayed(nextAlert, ALERT_INTERVAL_MILLIS);
    }

    private void soundFinished(MediaPlayer finished) {
        if (player == null || player != finished)
            return;
        stopSound();
        playNextAlert();
    }

    private void stopSound() {
        main.removeCallbacks(soundTimeout);
        if (player != null) {
            player.release();
            player = null;
        }
    }

    interface Result<T> {
        void accept(T value);
    }

    void recent(Result<String> result) {
        boolean queued = submit(() -> {
            StringBuilder rows = new StringBuilder();
            try (Cursor cursor = history.getReadableDatabase().query("detections", History.COLUMNS,
                    null, null, null, null, "_id DESC", "25")) {
                DateFormat date = DateFormat.getDateTimeInstance();
                while (cursor.moveToNext())
                    rows.append(date.format(new Date(cursor.getLong(0)))).append("  ")
                            .append(cursor.getString(2)).append("  ")
                            .append(cursor.getString(3)).append('\n');
            } catch (RuntimeException error) {
                Log.e(TAG, "Could not read detections", error);
                rows.setLength(0);
                rows.append("Could not read detection history.");
            }
            String message = rows.length() == 0 ? "No detections recorded." : rows.toString();
            main.post(() -> result.accept(message));
        });
        if (!queued)
            result.accept("Detection history is busy. Try again.");
    }

    void export(Uri destination, Result<Boolean> result) {
        if (destination == null || !ContentResolver.SCHEME_CONTENT.equals(destination.getScheme())) {
            result.accept(false);
            return;
        }
        boolean queued = submit(() -> {
            boolean success = false;
            try (Cursor cursor = history.getReadableDatabase().query("detections", History.COLUMNS,
                    null, null, null, null, "_id");
                 OutputStream output = application.getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null)
                    throw new IOException("Document provider did not open output");
                try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
                    writer.write("detected_at_epoch_ms,id_type,aircraft_id,transport\r\n");
                    while (cursor.moveToNext()) {
                        writer.write(Long.toString(cursor.getLong(0)));
                        for (int i = 1; i < History.COLUMNS.length; i++) {
                            writer.write(',');
                            writer.write(CsvText.encode(cursor.getString(i)));
                        }
                        writer.write("\r\n");
                    }
                }
                success = true;
            } catch (IOException | RuntimeException error) {
                Log.e(TAG, "Could not export detection history", error);
            }
            boolean exported = success;
            main.post(() -> result.accept(exported));
        });
        if (!queued)
            result.accept(false);
    }

    void close() {
        pause();
        storage.shutdown();
    }

    private static final class History extends SQLiteOpenHelper {
        static final String[] COLUMNS = {"detected_at_ms", "id_type", "aircraft_id", "transport"};

        History(Application application) {
            super(application, "remote-id-history.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase database) {
            database.execSQL("CREATE TABLE detections (_id INTEGER PRIMARY KEY, "
                    + "detected_at_ms INTEGER NOT NULL, id_type TEXT NOT NULL, "
                    + "aircraft_id TEXT NOT NULL, transport TEXT)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
            throw new IllegalStateException("Unknown detection history schema " + newVersion);
        }
    }
}
