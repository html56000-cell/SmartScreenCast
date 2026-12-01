package com.example.smartscreencast;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private static final int PICK_MEDIA_REQUEST = 101;
    private TextView statusText;
    private Button shareSelectedBtn;
    private Uri selectedUri;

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
        wifiStatus.setPadding(0, 16, 0, 28);

        Button castBtn = new Button(this);
        castBtn.setText("Start Screen Cast");
        castBtn.setOnClickListener(v -> {
            statusText.setText("Screen Cast selected");
            Toast.makeText(this, "Screen Cast selected", Toast.LENGTH_SHORT).show();
        });

        Button mediaBtn = new Button(this);
        mediaBtn.setText("Share Media");
        mediaBtn.setOnClickListener(v -> openGalleryOrFiles());

        shareSelectedBtn = new Button(this);
        shareSelectedBtn.setText("Share Selected File");
        shareSelectedBtn.setVisibility(View.GONE);
        shareSelectedBtn.setOnClickListener(v -> shareChosenMedia());

        statusText = new TextView(this);
        statusText.setText("Tap Share Media to open gallery");
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.BLUE);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 24, 0, 0);

        layout.addView(title);
        layout.addView(wifiStatus);
        layout.addView(castBtn);
        layout.addView(mediaBtn);
        layout.addView(shareSelectedBtn);
        layout.addView(statusText);

        setContentView(layout);
    }

    private void openGalleryOrFiles() {
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Select Media"), PICK_MEDIA_REQUEST);
        } catch (Exception e) {
            statusText.setText("Error: " + e.getMessage());
            Toast.makeText(this, "Cannot open gallery", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareChosenMedia() {
        if (selectedUri == null) {
            Toast.makeText(this, "Please select a file first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("*/*");
            shareIntent.putExtra(Intent.EXTRA_STREAM, selectedUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Share File"));
        } catch (Exception e) {
            statusText.setText("Share error: " + e.getMessage());
            Toast.makeText(this, "Cannot share file", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_MEDIA_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                selectedUri = uri;
                statusText.setText("Selected: " + uri.getLastPathSegment());
                shareSelectedBtn.setVisibility(View.VISIBLE);
            }
        }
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
