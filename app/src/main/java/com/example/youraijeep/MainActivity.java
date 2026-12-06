package com.example.youraijeep;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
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
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_RECORD_AUDIO = 101;

    private TextView tvStatus;
    private TextView tvHeard;
    private Button btnListen;
    private EditText etCommand;
    private Button btnSendText;
    private SpeechRecognizer speechRecognizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isListening = false;
    private boolean autoListenEnabled = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvHeard = findViewById(R.id.tvHeard);
        btnListen = findViewById(R.id.btnListen);
        etCommand = findViewById(R.id.etCommand);
        btnSendText = findViewById(R.id.btnSendText);

        initSpeechRecognizer();

        btnListen.setOnClickListener(v -> {
            autoListenEnabled = true;
            checkPermissionAndStart();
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

        checkPermissionAndStart();
    }

    private void processInputCommand(String rawText) {
        tvHeard.setText(rawText);
        String cmd = mapCommand(rawText);
        tvStatus.setText("CMD: " + cmd);
        // ඊළඟ පියවරේදී මෙතනින් BLE / JR-1816RXS-12V වෙත `cmd` යවමු
    }

    private void checkPermissionAndStart() {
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
        }
    }

    @Override
    protected void onDestroy() {
        autoListenEnabled = false;
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Throwable ignored) { }
            speechRecognizer = null;
        }
    }
}
