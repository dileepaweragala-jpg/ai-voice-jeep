package com.example.nirjon.bledemo4_advertising.util;

public class BLEUtil {
    static {
        System.loadLibrary("ble");
    }

    public static native void get_rf_payload(
        byte[] address,
        int addressLen,
        byte[] command,
        int commandLen,
        byte[] outPayload
    );
}
