package com.example.smartscreencast;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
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
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

public class MainActivity extends AppCompatActivity {

    private static final int PICK_MEDIA_REQUEST = 101;
    private static final int SERVER_PORT = 8080;
    private static final String PREFS_NAME = "SmartScreenCastPrefs";
    private static final String KEY_TV_IP = "saved_tv_ip";

    private TextView wifiStatus;
    private TextView projectModeText;
    private TextView statusText;
    private EditText tvIpInput;
    private ImageView previewImage;
    private Button projectModeBtn;
    private Button clearSelectionBtn;
    private Button localLinkBtn;
    private Button copyLinkBtn;

    private Uri selectedUri;
    private String selectedFileName = "None";
    private String selectedMimeType = "application/octet-stream";
    private String currentServerUrl = "";
    private long mediaVersion = 0L;
    private int projectModeIndex = 0;
    private final String[] projectModes = {
        "Duplicate (Browser Auto-Sync)",
        "Cast Only (System Display)",
        "Media Link (Manual / TV Browser)"
    };

    private ServerSocket serverSocket;
    private volatile boolean isServerRunning = false;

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

        projectModeText = new TextView(this);
        projectModeText.setText("Project Mode: " + projectModes[projectModeIndex]);
        projectModeText.setTextSize(14f);
        projectModeText.setTextColor(Color.BLACK);
        projectModeText.setGravity(Gravity.CENTER);
        projectModeText.setPadding(0, 12, 0, 6);

        projectModeBtn = new Button(this);
        projectModeBtn.setText("Switch Project Mode (Win+P Style)");
        projectModeBtn.setOnClickListener(v -> cycleProjectMode());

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

        localLinkBtn = new Button(this);
        localLinkBtn.setText("Start Local Media Link");
        localLinkBtn.setVisibility(View.GONE);
        localLinkBtn.setOnClickListener(v -> toggleLocalMediaServer());

        copyLinkBtn = new Button(this);
        copyLinkBtn.setText("Copy TV Link");
        copyLinkBtn.setVisibility(View.GONE);
        copyLinkBtn.setOnClickListener(v -> copyCurrentLink());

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
        statusText.setText("Ready for Samsung TV / Media");
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.BLUE);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 14, 0, 0);

        layout.addView(title);
        layout.addView(wifiStatus);
        layout.addView(refreshNetBtn);
        layout.addView(projectModeText);
        layout.addView(projectModeBtn);
        layout.addView(tvIpInput);
        layout.addView(testTvBtn);
        layout.addView(castBtn);
        layout.addView(mediaBtn);
        layout.addView(localLinkBtn);
        layout.addView(copyLinkBtn);
        layout.addView(clearSelectionBtn);
        layout.addView(previewImage);
        layout.addView(statusText);

        scrollView.addView(layout);
        setContentView(scrollView);
    }

    private void cycleProjectMode() {
        projectModeIndex = (projectModeIndex + 1) % projectModes.length;
        String mode = projectModes[projectModeIndex];
        projectModeText.setText("Project Mode: " + mode);

        if (projectModeIndex == 0) {
            statusText.setText("Duplicate Mode: Browser auto-syncs selected media");
            if (selectedUri != null && !isServerRunning) {
                String phoneIp = getLocalIpv4Address();
                if (phoneIp != null) {
                    startLocalMediaServer(phoneIp);
                }
            }
        } else if (projectModeIndex == 1) {
            statusText.setText("Cast Only Mode: Opening system Cast/Display settings");
            openCastSettings();
        } else {
            statusText.setText("Media Link Mode: Ready for browser link");
        }
    }

    private void copyCurrentLink() {
        if (currentServerUrl == null || currentServerUrl.isEmpty()) {
            Toast.makeText(this, "Start local link first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                ClipData clip = ClipData.newPlainText("TV Media Link", currentServerUrl);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) {
        }
    }

    private void toggleLocalMediaServer() {
        if (isServerRunning) {
            stopLocalMediaServer();
            localLinkBtn.setText("Start Local Media Link");
            copyLinkBtn.setVisibility(View.GONE);
            currentServerUrl = "";
            statusText.setText("Local media link stopped");
            return;
        }

        if (selectedUri == null) {
            Toast.makeText(this, "Select media first", Toast.LENGTH_SHORT).show();
            return;
        }

        String phoneIp = getLocalIpv4Address();
        if (phoneIp == null) {
            statusText.setText("Connect to Wi-Fi first to get Phone IP");
            Toast.makeText(this, "No Phone IP found", Toast.LENGTH_SHORT).show();
            return;
        }

        startLocalMediaServer(phoneIp);
    }

    private void startLocalMediaServer(String phoneIp) {
        isServerRunning = true;
        currentServerUrl = "http://" + phoneIp + ":" + SERVER_PORT + "/";
        localLinkBtn.setText("Stop Local Media Link");
        copyLinkBtn.setVisibility(View.VISIBLE);
        statusText.setText("Auto-Refresh Browser Link:\n" + currentServerUrl + "\nFile: " + selectedFileName);

        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(SERVER_PORT);
                while (isServerRunning && serverSocket != null && !serverSocket.isClosed()) {
                    Socket client = serverSocket.accept();
                    handleClientRequest(client);
                }
            } catch (Exception e) {
                if (isServerRunning) {
                    runOnUiThread(() -> statusText.setText("Server error: " + e.getMessage()));
                }
            } finally {
                stopLocalMediaServer();
            }
        }).start();
    }

    private long getMediaLength(Uri uri) {
        try (AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (afd != null && afd.getLength() > 0) {
                return afd.getLength();
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    private void handleClientRequest(Socket client) {
        try (Socket socket = client;
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             OutputStream rawOut = socket.getOutputStream();
             BufferedOutputStream out = new BufferedOutputStream(rawOut)) {

            String requestLine = reader.readLine();
            if (requestLine == null) return;
            boolean isHead = requestLine.startsWith("HEAD ");

            String headerLine;
            while ((headerLine = reader.readLine()) != null && !headerLine.isEmpty()) {
                // Consume request headers
            }

            if (selectedUri == null) {
                String notReady = "HTTP/1.1 404 Not Found\r\nContent-Type: text/plain\r\nConnection: close\r\n\r\nNo media selected";
                out.write(notReady.getBytes(StandardCharsets.UTF_8));
                out.flush();
                return;
            }

            if (requestLine.contains(" /version")) {
                String body = String.valueOf(mediaVersion);
                byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
                String resp = "HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=UTF-8\r\n"
                    + "Cache-Control: no-store\r\nContent-Length: " + bodyBytes.length + "\r\nConnection: close\r\n\r\n";
                out.write(resp.getBytes(StandardCharsets.UTF_8));
                if (!isHead) {
                    out.write(bodyBytes);
                }
                out.flush();
                return;
            }

            if (requestLine.contains(" / ") || requestLine.contains(" /index")) {
                String mediaTag;
                if (selectedMimeType.startsWith("image/")) {
                    mediaTag = "<img src='/media?v=" + mediaVersion + "' style='max-width:95%;max-height:80vh;'/>";
                } else if (selectedMimeType.startsWith("audio/")) {
                    mediaTag = "<audio src='/media?v=" + mediaVersion + "' controls autoplay loop style='width:90%;margin-top:30px;'></audio>";
                } else {
                    mediaTag = "<video src='/media?v=" + mediaVersion + "' controls autoplay loop playsinline style='max-width:95%;max-height:80vh;'></video>";
                }

                String html = "<html><head><meta charset='UTF-8'></head>"
                    + "<body style='background:#111;color:#fff;text-align:center;font-family:sans-serif;'>"
                    + "<h2>Smart Screen Cast (Auto Sync)</h2>"
                    + "<p>" + escapeHtml(selectedFileName) + "</p>"
                    + "<div id='mediaBox'>" + mediaTag + "</div>"
                    + "<script>"
                    + "var currentVer = '" + mediaVersion + "';"
                    + "setInterval(function(){"
                    + "  fetch('/version?t=' + Date.now(), {cache:'no-store'})"
                    + "    .then(function(r){ return r.text(); })"
                    + "    .then(function(v){ if(v && v.trim() !== currentVer){ location.reload(); } })"
                    + "    .catch(function(){});"
                    + "}, 2000);"
                    + "</script>"
                    + "</body></html>";

                byte[] htmlBytes = html.getBytes(StandardCharsets.UTF_8);
                String respHeaders = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=UTF-8\r\n"
                    + "Cache-Control: no-store\r\nContent-Length: " + htmlBytes.length + "\r\nConnection: close\r\n\r\n";
                out.write(respHeaders.getBytes(StandardCharsets.UTF_8));
                if (!isHead) {
                    out.write(htmlBytes);
                }
                out.flush();
                return;
            }

            long length = getMediaLength(selectedUri);
            try (InputStream in = getContentResolver().openInputStream(selectedUri)) {
                if (in == null) {
                    String err = "HTTP/1.1 500 Internal Server Error\r\nConnection: close\r\n\r\nCannot open file";
                    out.write(err.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    return;
                }
                StringBuilder headers = new StringBuilder();
                headers.append("HTTP/1.1 200 OK\r\n");
                headers.append("Content-Type: ").append(selectedMimeType).append("\r\n");
                headers.append("Cache-Control: no-store\r\n");
                if (length > 0) {
                    headers.append("Content-Length: ").append(length).append("\r\n");
                }
                headers.append("Access-Control-Allow-Origin: *\r\n");
                headers.append("Connection: close\r\n\r\n");
                out.write(headers.toString().getBytes(StandardCharsets.UTF_8));

                if (!isHead) {
                    byte[] buffer = new byte[16384];
                    int bytesRead;
                    while ((bytesRead = in.read(buffer)) != -1) {
                        out.write(buffer, 0, bytesRead);
                    }
                }
                out.flush();
            }
        } catch (Exception ignored) {
        }
    }

    private void stopLocalMediaServer() {
        isServerRunning = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }
        serverSocket = null;
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tvIpInput != null) {
            saveTvIp(tvIpInput.getText().toString().trim());
        }
    }

    @Override
    protected void onDestroy() {
        stopLocalMediaServer();
        super.onDestroy();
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
        stopLocalMediaServer();
        currentServerUrl = "";
        mediaVersion = 0L;
        localLinkBtn.setText("Start Local Media Link");
        localLinkBtn.setVisibility(View.GONE);
        copyLinkBtn.setVisibility(View.GONE);
        selectedUri = null;
        selectedFileName = "None";
        selectedMimeType = "application/octet-stream";
        previewImage.setImageDrawable(null);
        previewImage.setVisibility(View.GONE);
        clearSelectionBtn.setVisibility(View.GONE);
        statusText.setText("Selection cleared. Ready for Samsung TV / Media");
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
                boolean wasRunning = isServerRunning;
                stopLocalMediaServer();
                currentServerUrl = "";
                localLinkBtn.setText("Start Local Media Link");
                copyLinkBtn.setVisibility(View.GONE);

                selectedUri = uri;
                selectedFileName = getFileName(uri);
                String mime = getContentResolver().getType(uri);
                selectedMimeType = (mime != null && !mime.isEmpty()) ? mime : "application/octet-stream";
                mediaVersion = System.currentTimeMillis();

                if (selectedMimeType.startsWith("image/")) {
                    previewImage.setVisibility(View.VISIBLE);
                    previewImage.setImageURI(uri);
                } else if (selectedMimeType.startsWith("video/")) {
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

                localLinkBtn.setVisibility(View.VISIBLE);
                clearSelectionBtn.setVisibility(View.VISIBLE);
                statusText.setText("Selected: " + selectedFileName + "\nType: " + selectedMimeType);

                String phoneIp = getLocalIpv4Address();
                if (wasRunning && phoneIp != null) {
                    startLocalMediaServer(phoneIp);
                }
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
