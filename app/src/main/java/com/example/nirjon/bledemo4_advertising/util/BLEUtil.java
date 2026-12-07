
package com.example.nirjon.bledemo4_advertising.util;

public class BLEUtil {
    public static native void get_rf_payload(byte[] addr, int addrLen, byte[] cmd, int cmdLen, byte[] outPayload);

    static {
        System.loadLibrary("ble");
    }
}
