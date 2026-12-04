package com.example.youraijeep;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView tvStatus = findViewById(R.id.tvStatus);
        TextView tvHeard = findViewById(R.id.tvHeard);
        Button btnListen = findViewById(R.id.btnListen);

        btnListen.setOnClickListener(v -> {
            tvStatus.setText("Listening...");
            tvHeard.setText("UI working without crash");
        });
    }
}
