package com.example.smartscreencast;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private TextView selectedMediaText;

    private final ActivityResultLauncher<String> pickMediaLauncher =
        registerForActivityResult(new ActivityResultContracts.GetContent(), (Uri uri) -> {
            if (uri != null) {
                selectedMediaText.setText("Selected: " + uri.getLastPathSegment());
                Toast.makeText(this, "Media selected", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "No media selected", Toast.LENGTH_SHORT).show();
            }
        });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(Color.WHITE);
        layout.setPadding(40, 40, 40, 40);

        TextView title = new TextView(this);
        title.setText("Smart Screen Cast");
        title.setTextSize(24f);
        title.setTextColor(Color.BLACK);
        title.setGravity(Gravity.CENTER);

        TextView wifiStatus = new TextView(this);
        wifiStatus.setText(getWifiText());
        wifiStatus.setTextSize(15f);
        wifiStatus.setTextColor(Color.DKGRAY);
        wifiStatus.setGravity(Gravity.CENTER);
        wifiStatus.setPadding(0, 20, 0, 30);

        Button castBtn = new Button(this);
        castBtn.setText("Start Screen Cast");
        castBtn.setOnClickListener(v ->
            Toast.makeText(this, "Screen Cast coming in next step", Toast.LENGTH_SHORT).show()
        );

        Button mediaBtn = new Button(this);
        mediaBtn.setText("Share Media");
        mediaBtn.setOnClickListener(v -> pickMediaLauncher.launch("*/*"));

        selectedMediaText = new TextView(this);
        selectedMediaText.setText("No media selected yet");
        selectedMediaText.setTextSize(14f);
        selectedMediaText.setTextColor(Color.BLUE);
        selectedMediaText.setGravity(Gravity.CENTER);
        selectedMediaText.setPadding(0, 24, 0, 0);

        layout.addView(title);
        layout.addView(wifiStatus);
        layout.addView(castBtn);
        layout.addView(mediaBtn);
        layout.addView(selectedMediaText);

        setContentView(layout);
    }

    private String getWifiText() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                WifiInfo info = wm.getConnectionInfo();
                String ssid = (info != null && info.getSSID() != null) ? info.getSSID() : "Connected";
                return "Wi-Fi: " + ssid;
            }
            return "Wi-Fi is OFF";
        } catch (Exception e) {
            return "Wi-Fi status unavailable";
        }
    }
}
