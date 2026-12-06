package com.example.youraijeep;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Button;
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
    private SpeechRecognizer speechRecognizer;
    private boolean isListening = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvHeard = findViewById(R.id.tvHeard);
        btnListen = findViewById(R.id.btnListen);

        initSpeechRecognizer();

        btnListen.setOnClickListener(v -> checkPermissionAndStart());
        checkPermissionAndStart();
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
                tvHeard.setText("Check Google Speech services on phone");
                return;
            }

            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    isListening = true;
                    tvStatus.setText("Listening...");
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
                    tvStatus.setText("Tap button to retry (Code: " + error + ")");
                }

                @Override
                public void onResults(Bundle results) {
                    isListening = false;
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        String spoken = matches.get(0);
                        tvHeard.setText(spoken);
                        tvStatus.setText("Command ready: " + spoken.toLowerCase(Locale.ROOT));
                    } else {
                        tvStatus.setText("No speech matched");
                    }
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
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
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
                tvHeard.setText("Allow microphone permission to use voice");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Throwable ignored) { }
            speechRecognizer = null;
        }
    }
}
