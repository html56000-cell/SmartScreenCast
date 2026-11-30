package com.example.smartscreencast;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.util.DisplayMetrics;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_CODE_SCREEN_CAPTURE = 1001;
    private static final int SERVER_PORT = 8080;

    private MediaProjectionManager projectionManager;
    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;

    private TextView tvStatus, tvIpAddress;
    private Button btnToggleCast;

    private boolean isCasting = false;
    private volatile byte[] latestJpegFrame = null;
    private ServerSocket serverSocket;

    private int screenWidth = 720;
    private int screenHeight = 1280;
    private int screenDensity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvIpAddress = findViewById(R.id.tvIpAddress);
        btnToggleCast = findViewById(R.id.btnToggleCast);

        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        screenDensity = metrics.densityDpi;
        screenWidth = metrics.widthPixels / 2;
        screenHeight = metrics.heightPixels / 2;

        projectionManager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        tvIpAddress.setText("http://" + getLocalWifiIp() + ":" + SERVER_PORT);

        btnToggleCast.setOnClickListener(v -> {
            if (!isCasting) {
                startActivityForResult(projectionManager.createScreenCaptureIntent(), REQUEST_CODE_SCREEN_CAPTURE);
            } else {
                stopScreenMirroring();
            }
        });
    }

    private String getLocalWifiIp() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
            return Formatter.formatIpAddress(wm.getConnectionInfo().getIpAddress());
        }
        return "192.168.1.100";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_SCREEN_CAPTURE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                mediaProjection = projectionManager.getMediaProjection(resultCode, data);
                startScreenMirroring();
            } else {
                Toast.makeText(this, "اسکرین شیئرنگ کی اجازت نہیں دی گئی", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startScreenMirroring() {
        isCasting = true;
        tvStatus.setText("اسٹیٹس: لائیو اسکرین مررنگ جاری ہے");
        tvStatus.setTextColor(0xFF00FFCC);
        btnToggleCast.setText("مررنگ بند کریں");
        btnToggleCast.setBackgroundColor(0xFFDC2626);

        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2);
        virtualDisplay = mediaProjection.createVirtualDisplay(
                "SmartScreenMirror",
                screenWidth, screenHeight, screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(), null, null
        );

        imageReader.setOnImageAvailableListener(reader -> {
            Image image = null;
            try {
                image = reader.acquireLatestImage();
                if (image != null) {
                    Image.Plane[] planes = image.getPlanes();
                    ByteBuffer buffer = planes[0].getBuffer();
                    int pixelStride = planes[0].getPixelStride();
                    int rowStride = planes[0].getRowStride();
                    int rowPadding = rowStride - pixelStride * screenWidth;

                    Bitmap bitmap = Bitmap.createBitmap(
                            screenWidth + rowPadding / pixelStride,
                            screenHeight, Bitmap.Config.ARGB_8888
                    );
                    bitmap.copyPixelsFromBuffer(buffer);
                    Bitmap cropped = Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight);

                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    cropped.compress(Bitmap.CompressFormat.JPEG, 70, baos);
                    latestJpegFrame = baos.toByteArray();

                    bitmap.recycle();
                    cropped.recycle();
                }
            } catch (Exception ignored) {
            } finally {
                if (image != null) image.close();
            }
        }, new Handler(Looper.getMainLooper()));

        startLocalHttpServer();
    }

    private void startLocalHttpServer() {
        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(SERVER_PORT);
                while (isCasting) {
                    Socket client = serverSocket.accept();
                    handleTvClient(client);
                }
            } catch (Exception ignored) {}
        }).start();
    }

    private void handleTvClient(Socket client) {
        new Thread(() -> {
            try {
                OutputStream out = client.getOutputStream();
                byte[] inputBuf = new byte[1024];
                int read = client.getInputStream().read(inputBuf);
                String req = read > 0 ? new String(inputBuf, 0, read) : "";

                if (req.contains("GET /stream")) {
                    String header = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n\r\n";
                    out.write(header.getBytes());
                    while (isCasting && !client.isClosed()) {
                        if (latestJpegFrame != null) {
                            byte[] frame = latestJpegFrame;
                            String partHeader = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + frame.length + "\r\n\r\n";
                            out.write(partHeader.getBytes());
                            out.write(frame);
                            out.write("\r\n".getBytes());
                            out.flush();
                        }
                        Thread.sleep(60);
                    }
                } else {
                    String html = "<!DOCTYPE html><html><body style='margin:0;background:#000;display:flex;justify-content:center;align-items:center;height:100vh;'>" +
                            "<img src='/stream' style='max-width:100%;max-height:100%;object-fit:contain;'/></body></html>";
                    String response = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: " + html.length() + "\r\n\r\n" + html;
                    out.write(response.getBytes());
                    out.flush();
                }
                client.close();
            } catch (Exception ignored) {}
        }).start();
    }

    private void stopScreenMirroring() {
        isCasting = false;
        try {
            if (serverSocket != null) serverSocket.close();
            if (virtualDisplay != null) virtualDisplay.release();
            if (imageReader != null) imageReader.close();
            if (mediaProjection != null) mediaProjection.stop();
        } catch (Exception ignored) {}

        tvStatus.setText("اسٹیٹس: مررنگ روک دی گئی");
        tvStatus.setTextColor(0xFFFACC15);
        btnToggleCast.setText("اسکرین مررنگ شروع کریں");
        btnToggleCast.setBackgroundColor(0xFF00A884);
    }
}
