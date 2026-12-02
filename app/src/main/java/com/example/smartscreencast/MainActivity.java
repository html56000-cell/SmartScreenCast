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
import android.graphics.drawable.GradientDrawable;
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
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int PICK_MEDIA_REQUEST = 101;
    private static final int SERVER_PORT = 8080;
    private static final String PREFS_NAME = "SmartScreenCastPrefs";
    private static final String KEY_TV_IP = "saved_tv_ip";

    private static final int COLOR_BG = Color.parseColor("#0B1120");
    private static final int COLOR_CARD = Color.parseColor("#131C31");
    private static final int COLOR_BORDER = Color.parseColor("#24324D");
    private static final int COLOR_TEXT = Color.parseColor("#F8FAFC");
    private static final int COLOR_MUTED = Color.parseColor("#94A3B8");
    private static final int COLOR_PRIMARY = Color.parseColor("#0284C7");
    private static final int COLOR_SUCCESS = Color.parseColor("#0D9488");
    private static final int COLOR_DANGER = Color.parseColor("#DC2626");
    private static final int COLOR_NEUTRAL = Color.parseColor("#1E293B");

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
        scrollView.setBackgroundColor(COLOR_BG);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setBackgroundColor(COLOR_BG);
        layout.setPadding(32, 32, 32, 48);

        TextView title = new TextView(this);
        title.setText("Smart Screen Cast");
        title.setTextSize(25f);
        title.setTextColor(COLOR_TEXT);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, 6);

        TextView subtitle = new TextView(this);
        subtitle.setText("Fast Local Media & TV Cast Utility");
        subtitle.setTextSize(13f);
        subtitle.setTextColor(Color.parseColor("#38BDF8"));
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 0, 0, 16);

        LinearLayout netCard = createCardLayout();
        wifiStatus = new TextView(this);
        wifiStatus.setText(getWifiAndIpText());
        wifiStatus.setTextSize(14f);
        wifiStatus.setTextColor(COLOR_TEXT);
        wifiStatus.setGravity(Gravity.CENTER);
        wifiStatus.setPadding(0, 0, 0, 12);

        Button refreshNetBtn = createStyledButton("Refresh Network", COLOR_NEUTRAL, COLOR_TEXT);
        refreshNetBtn.setOnClickListener(v -> {
            wifiStatus.setText(getWifiAndIpText());
            statusText.setText("Network & IP updated");
        });

        netCard.addView(wifiStatus);
        netCard.addView(refreshNetBtn);

        LinearLayout modeCard = createCardLayout();
        projectModeText = new TextView(this);
        projectModeText.setText("Mode: " + projectModes[projectModeIndex]);
        projectModeText.setTextSize(14f);
        projectModeText.setTextColor(COLOR_TEXT);
        projectModeText.setGravity(Gravity.CENTER);
        projectModeText.setPadding(0, 0, 0, 10);

        projectModeBtn = createStyledButton("Switch Project Mode (Win+P Style)", COLOR_PRIMARY, Color.WHITE);
        projectModeBtn.setOnClickListener(v -> cycleProjectMode());

        tvIpInput = new EditText(this);
        tvIpInput.setHint("Enter TV IP (e.g. 192.168.1.50)");
        tvIpInput.setHintTextColor(COLOR_MUTED);
        tvIpInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        tvIpInput.setTextSize(14f);
        tvIpInput.setTextColor(COLOR_TEXT);
        tvIpInput.setGravity(Gravity.CENTER);
        tvIpInput.setPadding(20, 20, 20, 20);
        tvIpInput.setBackground(createInputBackground());
        LinearLayout.LayoutParams ipParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ipParams.setMargins(0, 14, 0, 10);
        tvIpInput.setLayoutParams(ipParams);

        String savedIp = loadSavedTvIp();
        if (!savedIp.isEmpty()) {
            tvIpInput.setText(savedIp);
        }

        Button testTvBtn = createStyledButton("Test TV Reachability", COLOR_NEUTRAL, COLOR_TEXT);
        testTvBtn.setOnClickListener(v -> checkTvReachability());

        Button castBtn = createStyledButton("Start Screen Cast", COLOR_NEUTRAL, COLOR_TEXT);
        castBtn.setOnClickListener(v -> openCastSettings());

        modeCard.addView(projectModeText);
        modeCard.addView(projectModeBtn);
        modeCard.addView(tvIpInput);
        modeCard.addView(testTvBtn);
        modeCard.addView(castBtn);

        LinearLayout mediaCard = createCardLayout();
        Button mediaBtn = createStyledButton("Share Media (Photo / Video / Audio)", COLOR_SUCCESS, Color.WHITE);
        mediaBtn.setOnClickListener(v -> openGalleryOrFiles());

        localLinkBtn = createStyledButton("Start Local Media Link", COLOR_PRIMARY, Color.WHITE);
        localLinkBtn.setVisibility(View.GONE);
        localLinkBtn.setOnClickListener(v -> toggleLocalMediaServer());

        copyLinkBtn = createStyledButton("Copy TV Link", COLOR_NEUTRAL, COLOR_TEXT);
        copyLinkBtn.setVisibility(View.GONE);
        copyLinkBtn.setOnClickListener(v -> copyCurrentLink());

        clearSelectionBtn = createStyledButton("Clear Selection", COLOR_DANGER, Color.WHITE);
        clearSelectionBtn.setVisibility(View.GONE);
        clearSelectionBtn.setOnClickListener(v -> clearMediaSelection());

        previewImage = new ImageView(this);
        previewImage.setVisibility(View.GONE);
        previewImage.setAdjustViewBounds(true);
        LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(360, 240);
        imgParams.setMargins(0, 14, 0, 8);
        previewImage.setLayoutParams(imgParams);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);

        mediaCard.addView(mediaBtn);
        mediaCard.addView(localLinkBtn);
        mediaCard.addView(copyLinkBtn);
        mediaCard.addView(clearSelectionBtn);
        mediaCard.addView(previewImage);

        LinearLayout statusCard = createCardLayout();
        statusText = new TextView(this);
        statusText.setText("Ready for Samsung TV / Media");
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.parseColor("#7DD3FC"));
        statusText.setGravity(Gravity.CENTER);
        statusCard.addView(statusText);

        layout.addView(title);
        layout.addView(subtitle);
        layout.addView(netCard);
        layout.addView(modeCard);
        layout.addView(mediaCard);
        layout.addView(statusCard);

        scrollView.addView(layout);
        setContentView(scrollView);
    }

    private LinearLayout createCardLayout() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(24, 24, 24, 24);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(24f);
        bg.setStroke(2, COLOR_BORDER);
        card.setBackground(bg);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 0, 0, 18);
        card.setLayoutParams(params);
        return card;
    }

    private GradientDrawable createInputBackground() {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(COLOR_BG);
        gd.setCornerRadius(16f);
        gd.setStroke(2, COLOR_BORDER);
        return gd;
    }

    private Button createStyledButton(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(14f);
        btn.setTextColor(textColor);
        btn.setAllCaps(false);
        btn.setPadding(24, 22, 24, 22);

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(18f);
        btn.setBackground(gd);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 6, 0, 6);
        btn.setLayoutParams(params);
        return btn;
    }

    private void setButtonTint(Button btn, int bgColor, int textColor) {
        btn.setTextColor(textColor);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(18f);
        btn.setBackground(gd);
    }

    private void cycleProjectMode() {
        projectModeIndex = (projectModeIndex + 1) % projectModes.length;
        String mode = projectModes[projectModeIndex];
        projectModeText.setText("Mode: " + mode);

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
            setButtonTint(localLinkBtn, COLOR_PRIMARY, Color.WHITE);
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
        setButtonTint(localLinkBtn, COLOR_DANGER, Color.WHITE);
        copyLinkBtn.setVisibility(View.VISIBLE);
        statusText.setText("Fast Stream Link:\n" + currentServerUrl + "\nFile: " + selectedFileName);

        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(SERVER_PORT);
                serverSocket.setReuseAddress(true);
                while (isServerRunning && serverSocket != null && !serverSocket.isClosed()) {
                    Socket client = serverSocket.accept();
                    new Thread(() -> handleClientRequest(client)).start();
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
             BufferedOutputStream out = new BufferedOutputStream(rawOut, 65536)) {

            String requestLine = reader.readLine();
            if (requestLine == null) return;
            boolean isHead = requestLine.startsWith("HEAD ");

            String rangeHeader = null;
            String headerLine;
            while ((headerLine = reader.readLine()) != null && !headerLine.isEmpty()) {
                if (headerLine.toLowerCase(Locale.US).startsWith("range:")) {
                    rangeHeader = headerLine.substring(6).trim();
                }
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
                    mediaTag = "<img src='/media?v=" + mediaVersion + "' style='max-width:95%;max-height:80vh;border-radius:12px;'/>";
                } else if (selectedMimeType.startsWith("audio/")) {
                    mediaTag = "<audio src='/media?v=" + mediaVersion + "' controls autoplay loop preload='metadata' style='width:90%;margin-top:30px;'></audio>";
                } else {
                    mediaTag = "<video src='/media?v=" + mediaVersion + "' controls autoplay loop playsinline preload='metadata' style='max-width:95%;max-height:80vh;border-radius:12px;background:#000;'></video>";
                }

                String html = "<html><head><meta charset='UTF-8'></head>"
                    + "<body style='background:#0b1120;color:#f8fafc;text-align:center;font-family:sans-serif;margin:0;padding:20px;'>"
                    + "<h2 style='color:#38bdf8;'>Smart Screen Cast</h2>"
                    + "<p style='color:#cbd5e1;'>" + escapeHtml(selectedFileName) + "</p>"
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

            long totalLength = getMediaLength(selectedUri);
            long startByte = 0;
            long endByte = (totalLength > 0) ? (totalLength - 1) : -1;
            boolean isPartial = false;

            if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLength > 0) {
                String rangeSpec = rangeHeader.substring(6).trim();
                String[] parts = rangeSpec.split("-", 2);
                try {
                    if (!parts[0].isEmpty()) {
                        startByte = Long.parseLong(parts[0].trim());
                    }
                    if (parts.length > 1 && !parts[1].isEmpty()) {
                        endByte = Long.parseLong(parts[1].trim());
                    }
                    if (startByte < 0) startByte = 0;
                    if (endByte >= totalLength) endByte = totalLength - 1;
                    if (startByte <= endByte) {
                        isPartial = true;
                    }
                } catch (Exception ignored) {
                    isPartial = false;
                }
            }

            try (InputStream in = getContentResolver().openInputStream(selectedUri)) {
                if (in == null) {
                    String err = "HTTP/1.1 500 Internal Server Error\r\nConnection: close\r\n\r\nCannot open file";
                    out.write(err.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    return;
                }

                long bytesToSend = -1;
                if (totalLength > 0) {
                    bytesToSend = (endByte - startByte) + 1;
                }

                StringBuilder headers = new StringBuilder();
                if (isPartial && totalLength > 0) {
                    headers.append("HTTP/1.1 206 Partial Content\r\n");
                    headers.append("Content-Range: bytes ").append(startByte).append("-").append(endByte).append("/").append(totalLength).append("\r\n");
                } else {
                    headers.append("HTTP/1.1 200 OK\r\n");
                }
                headers.append("Content-Type: ").append(selectedMimeType).append("\r\n");
                headers.append("Accept-Ranges: bytes\r\n");
                if (bytesToSend > 0) {
                    headers.append("Content-Length: ").append(bytesToSend).append("\r\n");
                }
                headers.append("Access-Control-Allow-Origin: *\r\n");
                headers.append("Connection: close\r\n\r\n");
                out.write(headers.toString().getBytes(StandardCharsets.UTF_8));

                if (!isHead) {
                    long skipped = 0;
                    while (skipped < startByte) {
                        long s = in.skip(startByte - skipped);
                        if (s <= 0) {
                            int b = in.read();
                            if (b == -1) break;
                            skipped++;
                        } else {
                            skipped += s;
                        }
                    }

                    byte[] buffer = new byte[65536];
                    long remaining = bytesToSend;
                    int bytesRead;
                    while ((bytesRead = in.read(buffer)) != -1) {
                        if (remaining > 0) {
                            int toWrite = (int) Math.min(bytesRead, remaining);
                            out.write(buffer, 0, toWrite);
                            remaining -= toWrite;
                            if (remaining == 0) break;
                        } else {
                            out.write(buffer, 0, bytesRead);
                        }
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
        setButtonTint(localLinkBtn, COLOR_PRIMARY, Color.WHITE);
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
                reachable = address.isReachable(1500);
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
                setButtonTint(localLinkBtn, COLOR_PRIMARY, Color.WHITE);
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
                    long size = getMediaLength(uri);
                    if (size > 0 && size <= 150L * 1024L * 1024L) {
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
            return retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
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
