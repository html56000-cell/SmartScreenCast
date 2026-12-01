package com.example.smartscreencast;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
    private static final String PREFS_NAME = "SmartScreenCastPrefs";
    private static final String KEY_TV_IP = "saved_tv_ip";

    private TextView wifiStatus;
    private TextView statusText;
    private EditText tvIpInput;
    private ImageView previewImage;
    private Button clearSelectionBtn;
    private Uri selectedUri;
    private String selectedFileName = "None";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.WHITE);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setBackgroundColor(Color.WHITE);
        layout.setPadding(36, 36, 36, 48);

        TextView title = new TextView(this);
        title.setText("Smart Screen Cast");
        title.setTextSize(24f);
        title.setTextColor(Color.BLACK);
        title.setGravity(Gravity.CENTER);

        wifiStatus = new TextView(this);
        wifiStatus.setText(getWifiAndIpText());
        wifiStatus.setTextSize(15f);
        wifiStatus.setTextColor(Color.DKGRAY);
        wifiStatus.setGravity(Gravity.CENTER);
        wifiStatus.setPadding(0, 12, 0, 12);

        Button refreshNetBtn = new Button(this);
        refreshNetBtn.setText("Refresh Network");
        refreshNetBtn.setOnClickListener(v -> {
            wifiStatus.setText(getWifiAndIpText());
            statusText.setText("Network & IP updated");
        });

        tvIpInput = new EditText(this);
        tvIpInput.setHint("Enter TV IP (e.g. 192.168.1.50)");
        tvIpInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        tvIpInput.setTextSize(14f);
        tvIpInput.setTextColor(Color.BLACK);
        tvIpInput.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ipParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ipParams.setMargins(0, 14, 0, 8);
        tvIpInput.setLayoutParams(ipParams);

        String savedIp = loadSavedTvIp();
        if (!savedIp.isEmpty()) {
            tvIpInput.setText(savedIp);
        }

        Button testTvBtn = new Button(this);
        testTvBtn.setText("Test TV Reachability");
        testTvBtn.setOnClickListener(v -> checkTvReachability());

        Button castBtn = new Button(this);
        castBtn.setText("Start Screen Cast");
        castBtn.setOnClickListener(v -> openCastSettings());

        Button mediaBtn = new Button(this);
        mediaBtn.setText("Share Media");
        mediaBtn.setOnClickListener(v -> openGalleryOrFiles());

        clearSelectionBtn = new Button(this);
        clearSelectionBtn.setText("Clear Selection");
        clearSelectionBtn.setVisibility(View.GONE);
        clearSelectionBtn.setOnClickListener(v -> clearMediaSelection());

        previewImage = new ImageView(this);
        previewImage.setVisibility(View.GONE);
        previewImage.setAdjustViewBounds(true);
        LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(360, 260);
        imgParams.setMargins(0, 16, 0, 10);
        previewImage.setLayoutParams(imgParams);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);

        statusText = new TextView(this);
        statusText.setText("Ready for TV / Media");
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.BLUE);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 14, 0, 0);

        layout.addView(title);
        layout.addView(wifiStatus);
        layout.addView(refreshNetBtn);
        layout.addView(tvIpInput);
        layout.addView(testTvBtn);
        layout.addView(castBtn);
        layout.addView(mediaBtn);
        layout.addView(clearSelectionBtn);
        layout.addView(previewImage);
        layout.addView(statusText);

        scrollView.addView(layout);
        setContentView(scrollView);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tvIpInput != null) {
            saveTvIp(tvIpInput.getText().toString().trim());
        }
    }

    private void saveTvIp(String ip) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_TV_IP, ip).apply();
    }

    private String loadSavedTvIp() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String saved = prefs.getString(KEY_TV_IP, "");
        return saved != null ? saved : "";
    }

    private void clearMediaSelection() {
        selectedUri = null;
        selectedFileName = "None";
        previewImage.setImageDrawable(null);
        previewImage.setVisibility(View.GONE);
        clearSelectionBtn.setVisibility(View.GONE);
        statusText.setText("Selection cleared. Ready for TV / Media");
    }

    private void checkTvReachability() {
        String targetIp = tvIpInput.getText().toString().trim();
        if (targetIp.isEmpty()) {
            statusText.setText("Please enter TV IP address first");
            Toast.makeText(this, "Enter TV IP", Toast.LENGTH_SHORT).show();
            return;
        }
        saveTvIp(targetIp);
        statusText.setText("Checking TV IP: " + targetIp + "...");
        new Thread(() -> {
            boolean reachable = false;
            try {
                InetAddress address = InetAddress.getByName(targetIp);
                reachable = address.isReachable(2000);
            } catch (Exception ignored) {
            }
            final boolean isOk = reachable;
            runOnUiThread(() -> {
                if (isOk) {
                    statusText.setText("TV Reachable on Wi-Fi: " + targetIp);
                } else {
                    statusText.setText("TV not reachable (check same Wi-Fi / IP): " + targetIp);
                }
            });
        }).start();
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
                selectedFileName = getFileName(uri);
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

                clearSelectionBtn.setVisibility(View.VISIBLE);
                statusText.setText("Selected: " + selectedFileName + "\nType: " + (mime != null ? mime : "Unknown"));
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
