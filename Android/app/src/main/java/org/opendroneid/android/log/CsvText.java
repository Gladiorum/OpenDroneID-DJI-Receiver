// SPDX-License-Identifier: Apache-2.0

package org.opendroneid.android.log;

/** Escapes text fields before exporting untrusted identifiers and descriptions. */
public final class CsvText {
    private CsvText() {}

    public static String encode(String text) {
        String value = text == null ? "" : text.replace("\u0000", "");
        int first = 0;
        while (first < value.length() && (Character.isWhitespace(value.charAt(first))
                || Character.isSpaceChar(value.charAt(first))
                || Character.getType(value.charAt(first)) == Character.FORMAT)) {
            first++;
        }
        if (!value.isEmpty() && ("\t\r\n".indexOf(value.charAt(0)) >= 0
                || (first < value.length() && "=+-@＝＋－＠".indexOf(value.charAt(first)) >= 0))) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
