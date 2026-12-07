// SPDX-License-Identifier: Apache-2.0
package org.opendroneid.android.bluetooth;

import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.opendroneid.android.Constants;
import org.opendroneid.android.log.LogMessageEntry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class TrackRetentionTest {
    @Test
    public void localTracksAreBoundedAndIdleTracksExpire() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            OpenDroneIdDataManager manager = new OpenDroneIdDataManager(new OpenDroneIdDataManager.Callback());
            byte[] frame = new byte[1 + Constants.MAX_MESSAGE_SIZE];
            frame[1] = 2;
            frame[2] = 0x11;
            frame[3] = 'A';
            manager.setReceiving(true);
            long timestamp = SystemClock.elapsedRealtimeNanos();
            for (int peer = 0; peer < 270; peer++)
                manager.receiveDataNaN(frame, peer, timestamp, new LogMessageEntry(), "NAN");
            assertEquals(256, manager.getAircraft().size());
            assertTrue(manager.receiveDataNaN(frame, 0, timestamp, new LogMessageEntry(), "NAN"));
            assertTrue(manager.expireAircraft(timestamp + 300_000_000_000L));
            assertTrue(manager.getAircraft().isEmpty());
            manager.setReceiving(false);
            assertFalse(manager.receiveDataNaN(frame, 0, timestamp, new LogMessageEntry(), "NAN"));
        });
    }
}
