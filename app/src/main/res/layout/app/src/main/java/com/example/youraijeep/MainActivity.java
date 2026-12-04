package com.example.youraijeep;

import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            TextView tv = new TextView(this);
            tv.setText("AI Voice Jeep - Safe Mode OK");
            tv.setTextSize(22f);
            tv.setPadding(48, 120, 48, 48);
            setContentView(tv);
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }
}
