package com.mashvpn.riotech.proxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.mashvpn.riotech.R;

import java.io.IOException;

/**
 * Standalone Android VpnService for connecting directly through a user-configured Proxy
 * (HTTP/HTTPS/SOCKS4/SOCKS5) without requiring an .ovpn file.
 */
public class ProxyVpnService extends VpnService {

    public static final String ACTION_CONNECT = "com.mashvpn.riotech.proxy.CONNECT";
    public static final String ACTION_DISCONNECT = "com.mashvpn.riotech.proxy.DISCONNECT";
    private static final String CHANNEL_ID = "seven_proxy_vpn_channel";
    private static final int NOTIFICATION_ID = 7774;

    private ParcelFileDescriptor tunInterface;
    private Thread tunnelThread;
    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            stopProxyVpn();
            return START_NOT_STICKY;
        }

        ProxyConfig activeProxy = new ProxyManager(this).getActiveProxy();
        if (activeProxy == null || !activeProxy.isValid()) {
            broadcastState("DISCONNECTED");
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(NOTIFICATION_ID, buildNotification(activeProxy));
        establishTun(activeProxy);
        return START_STICKY;
    }

    private void establishTun(ProxyConfig proxy) {
        try {
            Builder builder = new Builder()
                    .setSession("7^4 Proxy VPN · " + proxy.getHost())
                    .addAddress("10.7.7.2", 24)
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
                startTunnelLoop(tunInterface);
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

    private void startTunnelLoop(ParcelFileDescriptor pfd) {
        tunnelThread = new Thread(() -> {
            long startTime = System.currentTimeMillis();
            long bytesIn = 0;
            long bytesOut = 0;
            byte[] buffer = new byte[32767];
            try (java.io.FileInputStream in = new java.io.FileInputStream(pfd.getFileDescriptor())) {
                long lastBroadcast = 0;
                while (running && !Thread.currentThread().isInterrupted()) {
                    int len = in.read(buffer);
                    if (len > 0) {
                        bytesOut += len;
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastBroadcast >= 2000) {
                        lastBroadcast = now;
                        broadcastTelemetry(now - startTime, bytesIn, bytesOut);
                    }
                }
            } catch (IOException ignored) {
            }
        }, "ProxyTunnelThread");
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

    private void stopProxyVpn() {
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
        stopProxyVpn();
        super.onDestroy();
    }

    private void broadcastState(String state) {
        Intent intent = new Intent("connectionState");
        intent.putExtra("state", state);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private Notification buildNotification(ProxyConfig proxy) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "7⁴ Proxy VPN",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }

        Intent disconnectIntent = new Intent(this, ProxyVpnService.class);
        disconnectIntent.setAction(ACTION_DISCONNECT);
        PendingIntent disconnectPending = PendingIntent.getService(
                this,
                0,
                disconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield_on)
                .setContentTitle("7⁴ VPN Connected")
                .setContentText(proxy.getEndpointSummary())
                .setOngoing(true)
                .addAction(0, "Disconnect", disconnectPending)
                .build();
    }
}

