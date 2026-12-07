// SPDX-License-Identifier: Apache-2.0
package org.opendroneid.android.bluetooth;

import org.junit.Test;
import org.opendroneid.android.Constants;
import org.opendroneid.android.log.LogMessageEntry;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class DecoderInputTest {
    @Test
    public void decoderRejectsMissingAndShortInput() {
        assertNull(OpenDroneIdParser.parseData(null, 1, 0, new LogMessageEntry(), null));
        for (int length = 0; length < Constants.MAX_MESSAGE_SIZE; length++) {
            assertNull(OpenDroneIdParser.parseMessage(new byte[length], 0, 0,
                    new LogMessageEntry(), null, 0));
        }
    }

    @Test
    public void decoderRejectsOffsetsOutsideInput() {
        byte[] frame = new byte[Constants.MAX_MESSAGE_SIZE];
        for (int offset : new int[]{Integer.MIN_VALUE, -1, 1, Integer.MAX_VALUE}) {
            assertNull(OpenDroneIdParser.parseMessage(frame, offset, 0,
                    new LogMessageEntry(), null, 0));
        }
    }

    @Test
    public void ordinaryBasicIdDecodes() {
        byte[] frame = new byte[Constants.MAX_MESSAGE_SIZE];
        frame[0] = 2;
        frame[1] = 0x11;
        frame[2] = 'A';
        OpenDroneIdParser.Message<?> message = OpenDroneIdParser.parseMessage(
                frame, 0, 0, new LogMessageEntry(), null, 0);
        assertNotNull(message);
        assertEquals(OpenDroneIdParser.Type.BASIC_ID, message.header.type);
        assertEquals(2, message.header.version);
    }

    @Test
    public void syntheticInputsEitherDecodeOrAreRejected() {
        Random random = new Random(6102);
        for (int attempt = 0; attempt < 25_000; attempt++) {
            byte[] input = new byte[random.nextInt(260)];
            random.nextBytes(input);
            int offset = random.nextInt(20) - 5;
            OpenDroneIdParser.parseMessage(input, offset, 0, new LogMessageEntry(), null, 0);
            OpenDroneIdParser.parseData(input, offset, 0, new LogMessageEntry(), null);
        }
    }

    @Test
    public void transportAddressRequiresSixAsciiOctets() {
        assertEquals(0x021122334455L, OpenDroneIdDataManager.parseAddress("02:11:22:33:44:55"));
        assertEquals(-1, OpenDroneIdDataManager.parseAddress(null));
        assertEquals(-1, OpenDroneIdDataManager.parseAddress("02:11:22:33:44"));
        assertEquals(-1, OpenDroneIdDataManager.parseAddress("02-11-22-33-44-55"));
    }
}
