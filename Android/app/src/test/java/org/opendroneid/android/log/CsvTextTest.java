// SPDX-License-Identifier: Apache-2.0
package org.opendroneid.android.log;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CsvTextTest {
    @Test
    public void preservesDelimitersAndEscapesQuotesWithinOneField() {
        assertEquals("\"test, \"\"quoted\"\" field\"", CsvText.encode("test, \"quoted\" field"));
        assertEquals("\"id\"", CsvText.encode("id\u0000"));
        assertEquals("\"\"", CsvText.encode(null));
    }

    @Test
    public void neutralizesSpreadsheetMarkersAfterLeadingSpace() {
        assertEquals("\"' =1\"", CsvText.encode(" =1"));
        assertEquals("\"'\tplain\"", CsvText.encode("\tplain"));
        assertEquals("\"'＋sample\"", CsvText.encode("＋sample"));
    }

    @Test
    public void capturePayloadCopyHasABoundedRange() {
        byte[] source = new byte[256];
        assertNull(RidfWriter.odidPayload(source, -1));
        assertNull(RidfWriter.odidPayload(source, source.length));
        assertNull(RidfWriter.odidPayload(source, 0));
        assertEquals(255, RidfWriter.odidPayload(source, 1).length);
    }
}
