package com.mashvpn.riotech.proxy;

import android.text.TextUtils;
import android.util.Base64;

import java.nio.charset.StandardCharsets;

/**
 * Model representing a user-configured proxy endpoint for VPN tunneling,
 * including optional authentication, SNI, and custom HTTP payload support.
 */
public class ProxyConfig {
    private final String id;
    private final String name;
    private final ProxyType type;
    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String sni;
    private final boolean useSni;
    private final String customPayload;
    private final boolean usePayload;
    private final long createdAt;

    public ProxyConfig(
            String id,
            String name,
            ProxyType type,
            String host,
            int port,
            String username,
            String password,
            String sni,
            boolean useSni,
            String customPayload,
            boolean usePayload,
            long createdAt
    ) {
        this.id = id;
        this.name = name;
        this.type = type == null ? ProxyType.SOCKS5 : type;
        this.host = host == null ? "" : host.trim();
        this.port = port;
        this.username = username == null ? "" : username;
        this.password = password == null ? "" : password;
        this.sni = sni == null ? "" : sni.trim();
        this.useSni = useSni;
        this.customPayload = customPayload == null ? "" : customPayload;
        this.usePayload = usePayload;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public ProxyType getType() {
        return type;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getSni() {
        return sni;
    }

    public boolean isUseSni() {
        return useSni && !TextUtils.isEmpty(sni);
    }

    public String getCustomPayload() {
        return customPayload;
    }

    public boolean isUsePayload() {
        return usePayload && !TextUtils.isEmpty(customPayload);
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public boolean hasAuth() {
        return !TextUtils.isEmpty(username);
    }

    public boolean isValid() {
        return !TextUtils.isEmpty(host) && port > 0 && port <= 65535;
    }

    /**
     * Returns the Base64-encoded Basic auth header value for HTTP/HTTPS proxies,
     * or null if no username is configured.
     */
    public String toBasicAuthHeader() {
        if (!hasAuth()) return null;
        String credentials = username + ":" + password;
        String encoded = Base64.encodeToString(credentials.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        return "Basic " + encoded;
    }

    /**
     * Expands common custom payload placeholders ([crlf], [lf], [cr], [host], [port], [host_port]).
     */
    public String buildExpandedPayload(String targetHost, int targetPort) {
        if (!isUsePayload()) return "";
        String tHost = TextUtils.isEmpty(targetHost) ? host : targetHost;
        int tPort = targetPort > 0 ? targetPort : port;
        return customPayload
                .replace("[crlf]", "\r\n")
                .replace("[lf]", "\n")
                .replace("[cr]", "\r")
                .replace("[host_port]", tHost + ":" + tPort)
                .replace("[host]", tHost)
                .replace("[port]", String.valueOf(tPort));
    }

    public String getEndpointSummary() {
        StringBuilder sb = new StringBuilder(type.getDisplayName())
                .append(" · ")
                .append(host)
                .append(":")
                .append(port);
        if (hasAuth()) sb.append(" · Auth");
        if (isUseSni()) sb.append(" · SNI");
        if (isUsePayload()) sb.append(" · Payload");
        return sb.toString();
    }
}
