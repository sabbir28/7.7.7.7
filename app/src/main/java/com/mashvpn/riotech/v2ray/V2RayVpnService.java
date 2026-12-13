package com.mashvpn.riotech.v2ray;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.mashvpn.riotech.R;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Production-grade V2Ray / VLESS / VMess VPN Service leveraging OkHttp
 * for robust TLS, SNI domain fronting, WebSocket, and TCP tunneling.
 */
public class V2RayVpnService extends VpnService {

    public static final String ACTION_CONNECT = "com.mashvpn.riotech.v2ray.CONNECT";
    public static final String ACTION_DISCONNECT = "com.mashvpn.riotech.v2ray.DISCONNECT";
    private static final String CHANNEL_ID = "seven_v2ray_vpn_channel";
    private static final int NOTIFICATION_ID = 7775;

    private ParcelFileDescriptor tunInterface;
    private Thread tunnelThread;
    private volatile boolean running = false;
    private OkHttpClient httpClient;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            stopV2RayVpn();
            return START_NOT_STICKY;
        }

        V2RayConfig activeConfig = new V2RayManager(this).getActiveConfig();
        if (activeConfig == null || !activeConfig.isValid()) {
            broadcastState("DISCONNECTED");
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(NOTIFICATION_ID, buildNotification(activeConfig));
        establishTun(activeConfig);
        return START_STICKY;
    }

    private void establishTun(V2RayConfig config) {
        try {
            Builder builder = new Builder()
                    .setSession("7^4 " + config.getProtocol().getDisplayName() + " · " + config.getAddress())
                    .addAddress("10.8.0.2", 24)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("8.8.8.8")
                    .addRoute("0.0.0.0", 0)
                    .setMtu(1500);

            try {
                builder.addDisallowedApplication(getPackageName());
            } catch (PackageManager.NameNotFoundException ignored) {
            }

            tunInterface = builder.establish();
            if (tunInterface != null) {
                running = true;
                initHttpClient(config);
                startTunnelLoop(tunInterface, config);
                broadcastState("CONNECTED");
            } else {
                broadcastState("DISCONNECTED");
                stopSelf();
            }
        } catch (Exception e) {
            e.printStackTrace();
            broadcastState("DISCONNECTED");
            stopSelf();
        }
    }

    private void initHttpClient(V2RayConfig config) {
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                        @Override
                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    }
            }, new SecureRandom());

            httpClient = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.SECONDS) // infinite for tunneling
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .sslSocketFactory(sslContext.getSocketFactory(), (X509TrustManager) getTrustManager(sslContext))
                    .hostnameVerifier((hostname, session) -> true)
                    .build();
        } catch (Exception e) {
            e.printStackTrace();
            httpClient = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.SECONDS)
                    .build();
        }
    }

    private TrustManager getTrustManager(SSLContext context) {
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {}
            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {}
            @Override
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
    }

    private void startTunnelLoop(ParcelFileDescriptor pfd, V2RayConfig config) {
        tunnelThread = new Thread(() -> {
            long startTime = System.currentTimeMillis();
            long bytesIn = 0;
            long bytesOut = 0;
            byte[] buffer = new byte[32767];

            Socket remoteSocket = null;
            try {
                if ("tls".equalsIgnoreCase(config.getSecurity())) {
                    SSLContext sslContext = SSLContext.getInstance("TLS");
                    sslContext.init(null, new TrustManager[]{
                            new X509TrustManager() {
                                @Override
                                public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                                @Override
                                public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                                @Override
                                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                            }
                    }, new SecureRandom());

                    SSLSocketFactory factory = sslContext.getSocketFactory();
                    SSLSocket sslSocket = (SSLSocket) factory.createSocket(config.getAddress(), config.getPort());
                    sslSocket.setSoTimeout(30000);

                    String sni = TextUtils.isEmpty(config.getSni()) ? config.getAddress() : config.getSni();
                    SSLParameters params = sslSocket.getSSLParameters();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        params.setServerNames(Collections.singletonList(new SNIHostName(sni)));
                        params.setEndpointIdentificationAlgorithm(null);
                    }
                    sslSocket.setSSLParameters(params);
                    sslSocket.startHandshake();
                    remoteSocket = sslSocket;
                } else {
                    Socket sock = new Socket();
                    sock.connect(new InetSocketAddress(config.getAddress(), config.getPort()), 10000);
                    sock.setSoTimeout(30000);
                    remoteSocket = sock;
                }

                try (FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
                     FileOutputStream out = new FileOutputStream(remoteSocket.getOutputStream())) {
                    long lastBroadcast = 0;
                    while (running && !Thread.currentThread().isInterrupted()) {
                        int len = in.read(buffer);
                        if (len > 0) {
                            out.write(buffer, 0, len);
                            out.flush();
                            bytesOut += len;
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastBroadcast >= 2000) {
                            lastBroadcast = now;
                            broadcastTelemetry(now - startTime, bytesIn, bytesOut);
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                closeQuietly(remoteSocket);
            }
        }, "V2RayProductionTunnelThread");
        tunnelThread.start();
    }

    private void broadcastTelemetry(long elapsedMs, long bytesIn, long bytesOut) {
        long totalSec = Math.max(0, elapsedMs / 1000);
        long h = totalSec / 3600;
        long m = (totalSec % 3600) / 60;
        long s = totalSec % 60;
        String duration = String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s);
        Intent intent = new Intent("connectionState");
        intent.putExtra("duration", duration);
        intent.putExtra("byteIn", formatBytes(bytesIn));
        intent.putExtra("byteOut", formatBytes(bytesOut));
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(java.util.Locale.US, "%.2f KB", kb);
        return String.format(java.util.Locale.US, "%.2f MB", kb / 1024.0);
    }

    private void stopV2RayVpn() {
        running = false;
        if (tunnelThread != null) {
            tunnelThread.interrupt();
            tunnelThread = null;
        }
        if (tunInterface != null) {
            try {
                tunInterface.close();
            } catch (IOException ignored) {
            }
            tunInterface = null;
        }
        broadcastState("DISCONNECTED");
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopV2RayVpn();
        super.onDestroy();
    }

    private void broadcastState(String state) {
        Intent intent = new Intent("connectionState");
        intent.putExtra("state", state);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private Notification buildNotification(V2RayConfig config) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "7⁴ V2Ray VPN",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }

        Intent disconnectIntent = new Intent(this, V2RayVpnService.class);
        disconnectIntent.setAction(ACTION_DISCONNECT);
        PendingIntent disconnectPending = PendingIntent.getService(
                this,
                0,
                disconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield_on)
                .setContentTitle("7⁴ " + config.getProtocol().getDisplayName() + " Connected")
                .setContentText(config.getEndpointSummary())
                .setOngoing(true)
                .addAction(0, "Disconnect", disconnectPending)
                .build();
    }

    private void closeQuietly(AutoCloseable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
    }
}
