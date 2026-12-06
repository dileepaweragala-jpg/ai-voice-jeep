package com.example.youraijeep;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_RECORD_AUDIO = 101;
    private static final int REQ_BLE_PERMS = 102;

    private TextView tvStatus;
    private TextView tvHeard;
    private TextView tvBleStatus;
    private Button btnListen;
    private Button btnScanBle;
    private EditText etCommand;
    private Button btnSendText;

    private SpeechRecognizer speechRecognizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isListening = false;
    private boolean autoListenEnabled = true;

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothLeScanner bleScanner;
    private BluetoothGatt bluetoothGatt;
    private BluetoothGattCharacteristic writableCharacteristic;
    private boolean isScanning = false;
    private boolean connectingInProgress = false;
    private final ArrayList<String> foundDevices = new ArrayList<>();

    static {
        try {
            System.loadLibrary("ble");
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvHeard = findViewById(R.id.tvHeard);
        tvBleStatus = findViewById(R.id.tvBleStatus);
        btnListen = findViewById(R.id.btnListen);
        btnScanBle = findViewById(R.id.btnScanBle);
        etCommand = findViewById(R.id.etCommand);
        btnSendText = findViewById(R.id.btnSendText);

        initBluetooth();
        initSpeechRecognizer();

        btnListen.setOnClickListener(v -> {
            autoListenEnabled = true;
            checkAudioPermissionAndStart();
        });

        btnScanBle.setOnClickListener(v -> {
            connectingInProgress = false;
            writableCharacteristic = null;
            if (bluetoothGatt != null) {
                try {
                    bluetoothGatt.close();
                } catch (Throwable ignored) {
                }
                bluetoothGatt = null;
            }
            checkBlePermissionsAndScan();
        });

        btnSendText.setOnClickListener(v -> {
            String typed = etCommand.getText().toString().trim();
            if (!typed.isEmpty()) {
                processInputCommand(typed);
                etCommand.setText("");
            } else {
                tvStatus.setText("Type a command first");
            }
        });

        checkAudioPermissionAndStart();
    }

    private void initBluetooth() {
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
            if (manager != null) {
                bluetoothAdapter = manager.getAdapter();
            }
            if (bluetoothAdapter == null) {
                tvBleStatus.setText("BLE: Not supported on device");
            } else if (!bluetoothAdapter.isEnabled()) {
                tvBleStatus.setText("BLE: Turn ON Bluetooth & tap Scan");
            }
        } catch (Throwable e) {
            tvBleStatus.setText("BLE init error: " + e.getMessage());
        }
    }

    private String[] getRequiredBlePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.ACCESS_FINE_LOCATION
            };
        } else {
            return new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION
            };
        }
    }

    private boolean hasBlePermissions() {
        for (String perm : getRequiredBlePermissions()) {
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void checkBlePermissionsAndScan() {
        try {
            if (!hasBlePermissions()) {
                ActivityCompat.requestPermissions(this, getRequiredBlePermissions(), REQ_BLE_PERMS);
                return;
            }
            startBleScan();
        } catch (Throwable e) {
            tvBleStatus.setText("BLE perm error: " + e.getMessage());
        }
    }

    private void startBleScan() {
        try {
            if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) {
                tvBleStatus.setText("BLE: Enable Bluetooth first");
                return;
            }
            bleScanner = bluetoothAdapter.getBluetoothLeScanner();
            if (bleScanner == null) {
                tvBleStatus.setText("BLE: Scanner unavailable");
                return;
            }
            if (isScanning) {
                return;
            }

            foundDevices.clear();
            isScanning = true;
            tvBleStatus.setText("BLE: Scanning (15s)...");

            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();

            bleScanner.startScan(null, settings, leScanCallback);

            mainHandler.postDelayed(() -> {
                if (isScanning) {
                    stopBleScan();
                    if (!connectingInProgress && bluetoothGatt == null) {
                        if (foundDevices.isEmpty()) {
                            tvBleStatus.setText("BLE: 0 devices in 15s (check perms or if JR-1816RXS is 2.4GHz RF only)");
                        } else {
                            tvBleStatus.setText("Found (" + foundDevices.size() + "):\n" + String.join("\n", foundDevices));
                        }
                    }
                }
            }, 15000);
        } catch (SecurityException se) {
            isScanning = false;
            tvBleStatus.setText("BLE: Missing scan permission");
        } catch (Throwable e) {
            isScanning = false;
            tvBleStatus.setText("BLE scan error: " + e.getMessage());
        }
    }

    private void stopBleScan() {
        try {
            if (bleScanner != null && isScanning) {
                bleScanner.stopScan(leScanCallback);
            }
        } catch (Throwable ignored) {
        } finally {
            isScanning = false;
        }
    }

    private final ScanCallback leScanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            BluetoothDevice device = result.getDevice();
            String name = "";
            try {
                name = device.getName();
            } catch (SecurityException ignored) {
            }
            String addr = device.getAddress();
            String label = (name != null && !name.isEmpty()) ? name : "Unknown";
            String entry = label + " [" + addr + "] (RSSI:" + result.getRssi() + ")";

            if (!foundDevices.contains(entry)) {
                foundDevices.add(entry);
                runOnUiThread(() -> {
                    String current = tvBleStatus.getText().toString();
                    if (current.startsWith("BLE: Scanning")) {
                        tvBleStatus.setText("Found:\n" + entry);
                    } else {
                        tvBleStatus.setText(current + "\n" + entry);
                    }
                });
            }

            boolean isTarget = (name != null && (
                    name.toUpperCase(Locale.ROOT).contains("JR") ||
                    name.toUpperCase(Locale.ROOT).contains("CAR") ||
                    name.toUpperCase(Locale.ROOT).contains("JEEP") ||
                    name.toUpperCase(Locale.ROOT).contains("BLE")
            ));

            if (isTarget && !connectingInProgress) {
                connectingInProgress = true;
                stopBleScan();
                runOnUiThread(() -> tvBleStatus.setText("Connecting to " + entry + "..."));
                connectToDevice(device);
            }
        }
    };

    private void connectToDevice(BluetoothDevice device) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                bluetoothGatt = device.connectGatt(this, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
            } else {
                bluetoothGatt = device.connectGatt(this, false, gattCallback);
            }
        } catch (SecurityException se) {
            connectingInProgress = false;
            runOnUiThread(() -> tvBleStatus.setText("BLE: Connect permission denied"));
        } catch (Throwable e) {
            connectingInProgress = false;
            runOnUiThread(() -> tvBleStatus.setText("BLE connect error: " + e.getMessage()));
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                runOnUiThread(() -> tvBleStatus.setText("BLE Connected! Discovering services..."));
                try {
                    gatt.discoverServices();
                } catch (SecurityException ignored) {
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writableCharacteristic = null;
                connectingInProgress = false;
                runOnUiThread(() -> tvBleStatus.setText("BLE: Disconnected (tap Scan)"));
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                List<BluetoothGattService> services = gatt.getServices();
                BluetoothGattCharacteristic target = findWritableCharacteristic(services);
                writableCharacteristic = target;
                int svcCount = (services != null) ? services.size() : 0;

                if (target != null) {
                    String uuidShort = target.getUuid().toString().substring(0, 8);
                    runOnUiThread(() -> tvBleStatus.setText("BLE Ready (" + svcCount + " svc, char " + uuidShort + ")"));
                } else {
                    runOnUiThread(() -> tvBleStatus.setText("BLE Connected (" + svcCount + " svc, no write char)"));
                }
            } else {
                runOnUiThread(() -> tvBleStatus.setText("BLE service discovery failed: " + status));
            }
        }
    };

    private BluetoothGattCharacteristic findWritableCharacteristic(List<BluetoothGattService> services) {
        if (services == null) return null;
        for (BluetoothGattService service : services) {
            for (BluetoothGattCharacteristic ch : service.getCharacteristics()) {
                int props = ch.getProperties();
                if ((props & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                        || (props & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                    return ch;
                }
            }
        }
        return null;
    }

    private void sendCommandOverBle(String cmd) {
        if (bluetoothGatt == null || writableCharacteristic == null) {
            tvBleStatus.setText("BLE not ready for write -> " + cmd);
            return;
        }
        try {
            byte[] payload = (cmd + "\n").getBytes(StandardCharsets.UTF_8);
            writableCharacteristic.setValue(payload);
            boolean ok = bluetoothGatt.writeCharacteristic(writableCharacteristic);
            tvBleStatus.setText(ok ? ("BLE Sent: " + cmd) : ("BLE Write failed: " + cmd));
        } catch (SecurityException se) {
            tvBleStatus.setText("BLE write permission denied");
        } catch (Throwable e) {
            tvBleStatus.setText("BLE write error: " + e.getMessage());
        }
    }

    private void processInputCommand(String rawText) {
        tvHeard.setText(rawText);
        String cmd = mapCommand(rawText);
        tvStatus.setText("CMD: " + cmd);
        if (!cmd.startsWith("UNKNOWN")) {
            sendCommandOverBle(cmd);
        }
    }

    private void checkAudioPermissionAndStart() {
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.RECORD_AUDIO},
                        REQ_RECORD_AUDIO
                );
                return;
            }
            startListening();
        } catch (Throwable e) {
            tvStatus.setText("Permission error");
            tvHeard.setText(e.getMessage());
        }
    }

    private void initSpeechRecognizer() {
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                tvStatus.setText("Speech service unavailable");
                tvHeard.setText("Type a command below...");
                return;
            }

            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    isListening = true;
                    tvStatus.setText("Listening... Speak or type");
                }

                @Override
                public void onBeginningOfSpeech() {
                    tvStatus.setText("Hearing voice...");
                }

                @Override
                public void onRmsChanged(float rmsdB) { }

                @Override
                public void onBufferReceived(byte[] buffer) { }

                @Override
                public void onEndOfSpeech() {
                    isListening = false;
                    tvStatus.setText("Processing...");
                }

                @Override
                public void onError(int error) {
                    isListening = false;
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        tvStatus.setText("No speech heard, restarting...");
                        scheduleRestart(600);
                    } else {
                        tvStatus.setText("Tap button to retry (Code: " + error + ")");
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    isListening = false;
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        processInputCommand(matches.get(0));
                    }
                    scheduleRestart(900);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> partial = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (partial != null && !partial.isEmpty()) {
                        tvHeard.setText(partial.get(0));
                    }
                }

                @Override
                public void onEvent(int eventType, Bundle params) { }
            });
        } catch (Throwable e) {
            tvStatus.setText("Speech init error");
            tvHeard.setText(e.getMessage());
        }
    }

    private String mapCommand(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("forward") || lower.contains("go") || lower.contains("ahead")) {
            return "FORWARD";
        } else if (lower.contains("back") || lower.contains("backward") || lower.contains("reverse")) {
            return "BACK";
        } else if (lower.contains("left")) {
            return "LEFT";
        } else if (lower.contains("right")) {
            return "RIGHT";
        } else if (lower.contains("stop") || lower.contains("brake") || lower.contains("halt")) {
            return "STOP";
        }
        return "UNKNOWN (" + text + ")";
    }

    private void scheduleRestart(long delayMs) {
        if (!autoListenEnabled) return;
        mainHandler.removeCallbacksAndMessages(null);
        mainHandler.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed() && autoListenEnabled) {
                startListening();
            }
        }, delayMs);
    }

    private void startListening() {
        try {
            if (speechRecognizer == null) {
                initSpeechRecognizer();
            }
            if (speechRecognizer == null) {
                return;
            }
            if (isListening) {
                speechRecognizer.stopListening();
            }

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);

            speechRecognizer.startListening(intent);
        } catch (Throwable e) {
            tvStatus.setText("Start failed");
            tvHeard.setText(e.getMessage());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening();
            } else {
                tvStatus.setText("Microphone permission denied");
                tvHeard.setText("You can still type commands below");
            }
        } else if (requestCode == REQ_BLE_PERMS) {
            if (hasBlePermissions()) {
                startBleScan();
            } else {
                tvBleStatus.setText("BLE: Permissions denied");
            }
        }
    }

    @Override
    protected void onDestroy() {
        autoListenEnabled = false;
        mainHandler.removeCallbacksAndMessages(null);
        stopBleScan();
        if (bluetoothGatt != null) {
            try {
                bluetoothGatt.close();
            } catch (Throwable ignored) {
            }
            bluetoothGatt = null;
        }
        super.onDestroy();
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Throwable ignored) { }
            speechRecognizer = null;
        }
    }
}
