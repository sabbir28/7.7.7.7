package com.mashvpn.riotech.proxy;

import android.os.Build;
import android.text.TextUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Local TLS Proxy that accepts plain TCP from OpenVPN on 127.0.0.1
 * and forwards it over TLS. When a custom SNI hostname (bug host) is specified,
 * it connects directly to the SNI hostname on port 443 with TLS SNI extension,
 * enabling successful domain fronting and SNI tunneling.
 */
public class LocalTlsSniProxy {

    private final String remoteHost;
    private final int remotePort;
    private final String sniHostname;

    private ServerSocket serverSocket;
    private volatile boolean running = false;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public LocalTlsSniProxy(String remoteHost, int remotePort, String sniHostname) {
        this.remoteHost = remoteHost;
        this.remotePort = remotePort;
        this.sniHostname = sniHostname;
    }

    public int start() throws IOException {
        serverSocket = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        running = true;
        int localPort = serverSocket.getLocalPort();

        executor.execute(() -> {
            while (running && !serverSocket.isClosed()) {
                try {
                    Socket client = serverSocket.accept();
                    executor.execute(() -> handleClient(client));
                } catch (IOException e) {
                    if (running) {
                        e.printStackTrace();
                    }
                }
            }
        });

        return localPort;
    }

    private void handleClient(Socket client) {
        SSLSocket remote = null;
        try {
            // When SNI (bug host) is specified, connect to the SNI host instead of raw remote IP
            String targetHost = !TextUtils.isEmpty(sniHostname) ? sniHostname : remoteHost;
            int targetPort = remotePort > 0 ? remotePort : 443;

            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }
            }, new SecureRandom());

            SSLSocketFactory factory = sslContext.getSocketFactory();
            remote = (SSLSocket) factory.createSocket(targetHost, targetPort);
            remote.setSoTimeout(30000); // 30s read timeout

            if (!TextUtils.isEmpty(sniHostname)) {
                SSLParameters params = remote.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(sniHostname)));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    params.setEndpointIdentificationAlgorithm(null);
                }
                remote.setSSLParameters(params);
            }
            remote.startHandshake();

            final Socket localSock = client;
            final SSLSocket remoteSock = remote;

            executor.execute(() -> pipe(localSock, remoteSock));
            pipe(remoteSock, localSock);
        } catch (Exception e) {
            e.printStackTrace();
            closeQuietly(client);
            closeQuietly(remote);
        }
    }

    private void pipe(Socket src, Socket dst) {
        byte[] buf = new byte[16384];
        try {
            InputStream in = src.getInputStream();
            OutputStream out = dst.getOutputStream();
            int len;
            while (running && (len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
                out.flush();
            }
        } catch (IOException ignored) {
        } finally {
            closeQuietly(src);
            closeQuietly(dst);
        }
    }

    public void stop() {
        running = false;
        closeQuietly(serverSocket);
        executor.shutdownNow();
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
