package com.example.aivoicejeep; // <-- ඔබේ app එකේ package name එක මෙතනට දාන්න

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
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
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.example.nirjon.bledemo4_advertising.util.BLEUtil;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "AIJeepBLE";
    private static final int MANUFACTURER_ID = 65520; // 0xFFF0
    private static final int PERMISSION_REQUEST_CODE = 101;

    // Jeep protocol address & 8-byte command buffer
    private static final byte[] JEEP_ADDRESS = new byte[]{(byte) -63, (byte) -62, (byte) -61, (byte) -60, (byte) -59};
    private final byte[] commandDatas = new byte[]{51, (byte) -128, (byte) -128, (byte) -128, 0, 2, (byte) -52, (byte) -52};
    private final byte[] calculatedPayload = new byte[18];

    private BluetoothLeAdvertiser advertiser;
    private AdvertiseSettings advertiseSettings;
    private Timer advertiseTimer;
    private boolean isAdvertisingEnabled = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable autoStopRunnable;

    private SpeechRecognizer speechRecognizer;
    private TextView tvStatus;
    private EditText etCommand;

    private final AdvertiseCallback advertiseCallback = new AdvertiseCallback() {
        @Override
        public void onStartSuccess(AdvertiseSettings settingsInEffect) {
            Log.d(TAG, "BLE Advertise packet sent");
        }

        @Override
        public void onStartFailure(int errorCode) {
            Log.e(TAG, "BLE Advertise failed: " + errorCode);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        etCommand = findViewById(R.id.etCommand);
        Button btnSend = findViewById(R.id.btnSend);
        Button btnVoice = findViewById(R.id.btnVoice);

        requestRequiredPermissions();
        initBleAdvertiser();
        initSpeechRecognizer();

        btnSend.setOnClickListener(v -> {
            String cmd = etCommand.getText().toString().trim();
            if (!cmd.isEmpty()) {
                processCommand(cmd);
            }
        });

        btnVoice.setOnClickListener(v -> startVoiceListening());
    }

    private void requestRequiredPermissions() {
        ArrayList<String> permissions = new ArrayList<>();
        permissions.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            permissions.add(Manifest.permission.BLUETOOTH);
            permissions.add(Manifest.permission.BLUETOOTH_ADMIN);
        }
        ActivityCompat.requestPermissions(this, permissions.toArray(new String[0]), PERMISSION_REQUEST_CODE);
    }

    private void initBleAdvertiser() {
        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        if (manager == null) return;
        BluetoothAdapter adapter = manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            updateStatus("Bluetooth OFF - කරුණාකර Bluetooth ON කරන්න");
            return;
        }
        advertiser = adapter.getBluetoothLeAdvertiser();
        if (advertiser == null) {
            updateStatus("මෙම phone එක BLE Advertising සඳහා සහය නොදක්වයි");
            return;
        }

        advertiseSettings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setConnectable(true)
                .setTimeout(1000)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build();

        startAdvertiseLoop();
        updateStatus("BLE Advertiser Ready (Jeep Standby)");
    }

    private void startAdvertiseLoop() {
        isAdvertisingEnabled = true;
        if (advertiseTimer != null) {
            advertiseTimer.cancel();
        }
        advertiseTimer = new Timer(false);
        advertiseTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                if (!isAdvertisingEnabled || advertiser == null) return;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ActivityCompat.checkSelfPermission(MainActivity.this, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED) {
                    return;
                }
                try {
                    synchronized (commandDatas) {
                        BLEUtil.get_rf_payload(JEEP_ADDRESS, JEEP_ADDRESS.length, commandDatas, commandDatas.length, calculatedPayload);
                    }
                    advertiser.stopAdvertising(advertiseCallback);
                    AdvertiseData data = new AdvertiseData.Builder()
                            .addManufacturerData(MANUFACTURER_ID, calculatedPayload)
                            .build();
                    advertiser.startAdvertising(advertiseSettings, data, advertiseCallback);
                } catch (Exception e) {
                    Log.e(TAG, "Advertise loop error", e);
                }
            }
        }, 0L, 90L);
    }

    private void processCommand(String rawCommand) {
        String cmd = rawCommand.toUpperCase(Locale.ROOT).trim();
        if (autoStopRunnable != null) {
            handler.removeCallbacks(autoStopRunnable);
        }

        synchronized (commandDatas) {
            // Reset movement to neutral before applying new command
            commandDatas[1] = (byte) -128; // Turn neutral
            commandDatas[2] = (byte) -128; // Speed stop
            commandDatas[3] = (byte) -128; // Brake off

            if (cmd.contains("PAIR") || cmd.contains("CONNECT") || cmd.contains("MATCH")) {
                commandDatas[0] = 85; // 0x55 pairing mode
                updateStatus("Command: PAIR (1.5s)");
                handler.postDelayed(() -> {
                    synchronized (commandDatas) {
                        commandDatas[0] = 51; // Back to 0x33 normal
                    }
                }, 1500);
                return;
            } else if (cmd.contains("FORWARD") || cmd.contains("GO") || cmd.contains("FRONT")) {
                commandDatas[2] = (byte) -193; // Speed Level 2 Forward
                updateStatus("Command: FORWARD");
                scheduleAutoStop(2000);
            } else if (cmd.contains("BACK") || cmd.contains("REVERSE")) {
                commandDatas[2] = (byte) -63; // Speed Level 2 Backward
                updateStatus("Command: BACKWARD");
                scheduleAutoStop(2000);
            } else if (cmd.contains("LEFT")) {
                commandDatas[1] = (byte) -45; // Turn Left
                commandDatas[2] = (byte) -145; // Slow Forward while turning
                updateStatus("Command: LEFT");
                scheduleAutoStop(1500);
            } else if (cmd.contains("RIGHT")) {
                commandDatas[1] = (byte) 45; // Turn Right
                commandDatas[2] = (byte) -145; // Slow Forward while turning
                updateStatus("Command: RIGHT");
                scheduleAutoStop(1500);
            } else if (cmd.contains("LIGHT ON")) {
                commandDatas[5] = (byte) (commandDatas[5] | 2);
                updateStatus("Command: LIGHT ON");
            } else if (cmd.contains("LIGHT OFF")) {
                commandDatas[5] = (byte) (commandDatas[5] & 253);
                updateStatus("Command: LIGHT OFF");
            } else if (cmd.contains("STOP") || cmd.contains("BRAKE")) {
                commandDatas[3] = 0; // Brake ON
                updateStatus("Command: STOP");
            } else {
                updateStatus("Unknown Command: " + cmd);
                return;
            }
        }
    }

    private void scheduleAutoStop(long delayMs) {
        autoStopRunnable = () -> {
            synchronized (commandDatas) {
                commandDatas[1] = (byte) -128;
                commandDatas[2] = (byte) -128;
                commandDatas[3] = (byte) -128;
            }
            updateStatus("Auto STOP (Standby)");
        };
        handler.postDelayed(autoStopRunnable, delayMs);
    }

    private void initSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { updateStatus("Listening..."); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) { updateStatus("Voice Error: " + error); }
            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    String spokenText = matches.get(0);
                    etCommand.setText(spokenText);
                    processCommand(spokenText);
                }
            }
        });
    }

    private void startVoiceListening() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Microphone permission අවශ්‍යයි", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US);
        speechRecognizer.startListening(intent);
    }

    private void updateStatus(String text) {
        runOnUiThread(() -> tvStatus.setText(text));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isAdvertisingEnabled = false;
        if (advertiseTimer != null) {
            advertiseTimer.cancel();
        }
        if (advertiser != null) {
            try {
                advertiser.stopAdvertising(advertiseCallback);
            } catch (Exception ignored) {}
        }
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
        }
    }
}
