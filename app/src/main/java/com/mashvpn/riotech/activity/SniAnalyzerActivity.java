package com.mashvpn.riotech.activity;

import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.utils.Utils;

import java.net.InetAddress;
import java.net.InetSocketAddress;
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

public class SniAnalyzerActivity extends AppCompatActivity {

    private TextInputEditText etTargetSni;
    private MaterialButton btnRunAnalysis;
    private ProgressBar analysisProgress;
    private View resultsCard;
    private TextView tvVerdict;
    private TextView tvDetailsLog;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sni_analyzer);

        Utils.setTools("SNI & Bug Host Analyzer", this);

        etTargetSni = findViewById(R.id.etTargetSni);
        btnRunAnalysis = findViewById(R.id.btnRunAnalysis);
        analysisProgress = findViewById(R.id.analysisProgress);
        resultsCard = findViewById(R.id.resultsCard);
        tvVerdict = findViewById(R.id.tvVerdict);
        tvDetailsLog = findViewById(R.id.tvDetailsLog);

        btnRunAnalysis.setOnClickListener(v -> {
            String host = etTargetSni.getText() == null ? "" : etTargetSni.getText().toString().trim();
            if (TextUtils.isEmpty(host)) {
                etTargetSni.setError("Enter a target SNI host");
                return;
            }
            runAnalysis(host);
        });
    }

    private void runAnalysis(String host) {
        btnRunAnalysis.setEnabled(false);
        analysisProgress.setVisibility(View.VISIBLE);
        resultsCard.setVisibility(View.VISIBLE);
        tvVerdict.setText("Verdict: Running diagnostics...");
        tvDetailsLog.setText("Initializing diagnostics for: " + host + "\n");

        executor.execute(() -> {
            StringBuilder log = new StringBuilder();
            boolean dnsSuccess = false;
            boolean tcpSuccess = false;
            boolean tlsSuccess = false;
            String resolvedIp = "";
            long connectTimeMs = -1;
            String certInfo = "";

            // Step 1: DNS Resolution
            log.append("[1/3] DNS Resolution...\n");
            try {
                long startDns = System.currentTimeMillis();
                InetAddress addr = InetAddress.getByName(host);
                long dnsTime = System.currentTimeMillis() - startDns;
                resolvedIp = addr.getHostAddress();
                dnsSuccess = true;
                log.append("  -> Resolved IP: ").append(resolvedIp).append(" (").append(dnsTime).append("ms)\n\n");
            } catch (Exception e) {
                log.append("  -> DNS Resolution Failed: ").append(e.getMessage()).append("\n\n");
            }

            // Step 2: TCP Reachability (Port 443)
            if (dnsSuccess) {
                log.append("[2/3] TCP Port 443 Reachability...\n");
                try {
                    long startTcp = System.currentTimeMillis();
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress(resolvedIp, 443), 5000);
                        connectTimeMs = System.currentTimeMillis() - startTcp;
                        tcpSuccess = true;
                        log.append("  -> TCP Connected successfully in ").append(connectTimeMs).append("ms\n\n");
                    }
                } catch (Exception e) {
                    log.append("  -> TCP Connection Failed: ").append(e.getMessage()).append("\n\n");
                }
            } else {
                log.append("[2/3] TCP Port 443 Reachability... SKIPPED (DNS failed)\n\n");
            }

            // Step 3: TLS Handshake & SNI Compatibility
            if (tcpSuccess) {
                log.append("[3/3] TLS Handshake & SNI Extension Test...\n");
                SSLSocket sslSocket = null;
                try {
                    SSLContext context = SSLContext.getInstance("TLS");
                    context.init(null, new TrustManager[]{
                            new X509TrustManager() {
                                @Override
                                public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                                @Override
                                public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                                @Override
                                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                            }
                    }, new SecureRandom());

                    SSLSocketFactory factory = context.getSocketFactory();
                    sslSocket = (SSLSocket) factory.createSocket(resolvedIp, 443);
                    sslSocket.setSoTimeout(6000);

                    SSLParameters params = sslSocket.getSSLParameters();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        params.setServerNames(Collections.singletonList(new SNIHostName(host)));
                        params.setEndpointIdentificationAlgorithm(null);
                    }
                    sslSocket.setSSLParameters(params);

                    long startTls = System.currentTimeMillis();
                    sslSocket.startHandshake();
                    long tlsTime = System.currentTimeMillis() - startTls;
                    tlsSuccess = true;

                    X509Certificate[] certs = (X509Certificate[]) sslSocket.getSession().getPeerCertificates();
                    if (certs != null && certs.length > 0) {
                        certInfo = "Subject: " + certs[0].getSubjectDN().getName() + "\nIssuer: " + certs[0].getIssuerDN().getName();
                    }

                    log.append("  -> TLS Handshake SUCCESS in ").append(tlsTime).append("ms\n");
                    log.append("  -> Cipher Suite: ").append(sslSocket.getSession().getCipherSuite()).append("\n");
                    if (!TextUtils.isEmpty(certInfo)) {
                        log.append("  -> Server Certificate Info:\n").append(certInfo).append("\n");
                    }
                    log.append("\n");
                } catch (Exception e) {
                    log.append("  -> TLS Handshake Failed: ").append(e.getMessage()).append("\n\n");
                } finally {
                    if (sslSocket != null) {
                        try { sslSocket.close(); } catch (Exception ignored) {}
                    }
                }
            } else {
                log.append("[3/3] TLS Handshake & SNI Test... SKIPPED (TCP failed)\n\n");
            }

            final boolean success = dnsSuccess && tcpSuccess && tlsSuccess;
            final String finalLog = log.toString();
            final String verdictText = success
                    ? "Verdict: ✓ Valid Bug Host / SNI Tunnel Ready (Fully compatible with TLS SNI)"
                    : "Verdict: ✗ Unsuitable for SNI Tunneling (Failed at " + (!dnsSuccess ? "DNS" : (!tcpSuccess ? "TCP Port 443" : "TLS Handshake")) + ")";

            runOnUiThread(() -> {
                analysisProgress.setVisibility(View.GONE);
                btnRunAnalysis.setEnabled(true);
                tvVerdict.setText(verdictText);
                tvDetailsLog.setText(finalLog);
            });
        });
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
