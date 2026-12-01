package com.example.smartscreencast;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

public class MainActivity extends AppCompatActivity {

    private static final int PICK_MEDIA_REQUEST = 101;
    private TextView statusText;
    private ImageView previewImage;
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
        wifiStatus.setText(getWifiAndIpText());
        wifiStatus.setTextSize(15f);
        wifiStatus.setTextColor(Color.DKGRAY);
        wifiStatus.setGravity(Gravity.CENTER);
        wifiStatus.setPadding(0, 16, 0, 24);

        Button castBtn = new Button(this);
        castBtn.setText("Start Screen Cast");
        castBtn.setOnClickListener(v -> openCastSettings());

        Button mediaBtn = new Button(this);
        mediaBtn.setText("Share Media");
        mediaBtn.setOnClickListener(v -> openGalleryOrFiles());

        previewImage = new ImageView(this);
        previewImage.setVisibility(View.GONE);
        previewImage.setAdjustViewBounds(true);
        LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(360, 260);
        imgParams.setMargins(0, 20, 0, 12);
        previewImage.setLayoutParams(imgParams);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);

        statusText = new TextView(this);
        statusText.setText("Ready for TV / Media");
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.BLUE);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 16, 0, 0);

        layout.addView(title);
        layout.addView(wifiStatus);
        layout.addView(castBtn);
        layout.addView(mediaBtn);
        layout.addView(previewImage);
        layout.addView(statusText);

        setContentView(layout);
    }

    private void openCastSettings() {
        try {
            Intent castIntent = new Intent(Settings.ACTION_CAST_SETTINGS);
            startActivity(castIntent);
            statusText.setText("Opened Cast settings for TV");
        } catch (Exception e) {
            try {
                Intent displayIntent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
                startActivity(displayIntent);
                statusText.setText("Opened Display settings");
            } catch (Exception ex) {
                statusText.setText("Cast settings not supported on this device");
                Toast.makeText(this, "Cast settings unavailable", Toast.LENGTH_SHORT).show();
            }
        }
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

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_MEDIA_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                selectedUri = uri;
                String name = getFileName(uri);
                String mime = getContentResolver().getType(uri);

                if (mime != null && mime.startsWith("image/")) {
                    previewImage.setVisibility(View.VISIBLE);
                    previewImage.setImageURI(uri);
                } else if (mime != null && mime.startsWith("video/")) {
                    Bitmap frame = getVideoFrame(uri);
                    if (frame != null) {
                        previewImage.setVisibility(View.VISIBLE);
                        previewImage.setImageBitmap(frame);
                    } else {
                        previewImage.setVisibility(View.GONE);
                    }
                } else {
                    previewImage.setVisibility(View.GONE);
                }

                statusText.setText("Selected: " + name + "\nType: " + (mime != null ? mime : "Unknown"));
            }
        }
    }

    private Bitmap getVideoFrame(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            return retriever.getFrameAtTime();
        } catch (Exception e) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private String getFileName(Uri uri) {
        String result = uri.getLastPathSegment();
        try {
            ContentResolver resolver = getContentResolver();
            Cursor cursor = resolver.query(uri, null, null, null, null);
            if (cursor != null) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    String displayName = cursor.getString(nameIndex);
                    if (displayName != null && !displayName.isEmpty()) {
                        result = displayName;
                    }
                }
                cursor.close();
            }
        } catch (Exception ignored) {
        }
        return result != null ? result : "Media file";
    }

    private String getWifiAndIpText() {
        String wifiPart = "Wi-Fi: unavailable";
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                WifiInfo info = wm.getConnectionInfo();
                String ssid = (info != null && info.getSSID() != null) ? info.getSSID() : "Connected";
                wifiPart = "Wi-Fi: " + ssid;
            } else {
                wifiPart = "Wi-Fi is OFF";
            }
        } catch (Exception e) {
            wifiPart = "Wi-Fi status unavailable";
        }

        String ip = getLocalIpv4Address();
        return wifiPart + "\nLocal IP: " + (ip != null ? ip : "Not connected");
    }

    private String getLocalIpv4Address() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        String host = addr.getHostAddress();
                        if (host != null && !host.startsWith("127.")) {
                            return host;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
