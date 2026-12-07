// SPDX-License-Identifier: Apache-2.0
package org.opendroneid.android.log;

import android.content.Context;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class LocalCaptureTest {
    @Test
    public void closeDrainsQueuedRecordIntoLocalCsvAndRidf() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File csv = File.createTempFile("test-capture-", ".csv", context.getCacheDir());
        File ridf = new File(csv.getPath().replaceFirst("\\.csv$", ".ridf"));
        LogWriter writer = new LogWriter(csv, true);
        try {
            writer.logNaN(2, SystemClock.elapsedRealtimeNanos(), 1,
                    new byte[]{0, 2, 0}, "NAN", new StringBuilder(CsvText.encode("test record")));
            writer.close();
            boolean hasData = false;
            for (int attempt = 0; attempt < 80 && !hasData; attempt++) {
                try (BufferedReader reader = new BufferedReader(new FileReader(csv))) {
                    reader.readLine();
                    String row = reader.readLine();
                    hasData = row != null && row.contains("test record") && ridf.length() > 8;
                }
                if (!hasData)
                    SystemClock.sleep(25);
            }
            assertTrue("Local capture did not flush the queued record", hasData);
        } finally {
            writer.close();
            csv.delete();
            ridf.delete();
        }
    }
}
