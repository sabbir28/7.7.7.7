package com.mashvpn.riotech.proxy;

import android.text.TextUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Approach A: Local TLS Proxy that accepts plain TCP from OpenVPN on 127.0.0.1
 * and forwards it over TLS with a custom SNI hostname to the remote server.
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
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            remote = (SSLSocket) factory.createSocket(remoteHost, remotePort);

            if (!TextUtils.isEmpty(sniHostname)) {
                SSLParameters params = remote.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(sniHostname)));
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

