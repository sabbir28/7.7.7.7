package com.mashvpn.riotech.v2ray;

import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class V2RayConfig {
    private String id;
    private String name;
    private V2RayProtocol protocol;
    private String address;
    private int port;
    private String uuid;
    private String flow;
    private String encryption;
    private String security; // tls, none, xtls
    private String sni;
    private String path;
    private String host;
    private long createdAt;

    public V2RayConfig() {
        this.id = UUID.randomUUID().toString();
        this.protocol = V2RayProtocol.VLESS;
        this.port = 443;
        this.encryption = "none";
        this.security = "tls";
        this.createdAt = System.currentTimeMillis();
    }

    public V2RayConfig(String id, String name, V2RayProtocol protocol, String address, int port,
                       String uuid, String flow, String encryption, String security, String sni,
                       String path, String host, long createdAt) {
        this.id = TextUtils.isEmpty(id) ? UUID.randomUUID().toString() : id;
        this.name = name == null ? "V2Ray Profile" : name;
        this.protocol = protocol == null ? V2RayProtocol.VLESS : protocol;
        this.address = address == null ? "" : address.trim();
        this.port = port > 0 ? port : 443;
        this.uuid = uuid == null ? "" : uuid.trim();
        this.flow = flow == null ? "" : flow.trim();
        this.encryption = encryption == null ? "none" : encryption.trim();
        this.security = security == null ? "tls" : security.trim();
        this.sni = sni == null ? "" : sni.trim();
        this.path = path == null ? "" : path.trim();
        this.host = host == null ? "" : host.trim();
        this.createdAt = createdAt > 0 ? createdAt : System.currentTimeMillis();
    }

    public static V2RayConfig parseUri(String uriStr) {
        if (TextUtils.isEmpty(uriStr)) return null;
        try {
            uriStr = uriStr.trim();
            if (uriStr.toLowerCase().startsWith("vless://")) {
                return parseVlessUri(uriStr);
            } else if (uriStr.toLowerCase().startsWith("vmess://")) {
                return parseVmessUri(uriStr);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private static V2RayConfig parseVlessUri(String uri) {
        try {
            V2RayConfig cfg = new V2RayConfig();
            cfg.setProtocol(V2RayProtocol.VLESS);

            String clean = uri.substring(8);
            String name = "";
            int hashIdx = clean.indexOf('#');
            if (hashIdx >= 0) {
                name = java.net.URLDecoder.decode(clean.substring(hashIdx + 1), "UTF-8");
                clean = clean.substring(0, hashIdx);
            }

            String query = "";
            int qIdx = clean.indexOf('?');
            if (qIdx >= 0) {
                query = clean.substring(qIdx + 1);
                clean = clean.substring(0, qIdx);
            }

            int atIdx = clean.indexOf('@');
            if (atIdx >= 0) {
                cfg.setUuid(clean.substring(0, atIdx));
                clean = clean.substring(atIdx + 1);
            }

            int colonIdx = clean.lastIndexOf(':');
            if (colonIdx >= 0) {
                cfg.setAddress(clean.substring(0, colonIdx));
                cfg.setPort(Integer.parseInt(clean.substring(colonIdx + 1)));
            } else {
                cfg.setAddress(clean);
                cfg.setPort(443);
            }

            if (!TextUtils.isEmpty(query)) {
                for (String param : query.split("&")) {
                    String[] kv = param.split("=");
                    if (kv.length == 2) {
                        String k = kv[0].toLowerCase();
                        String v = java.net.URLDecoder.decode(kv[1], "UTF-8");
                        if (k.equals("sni")) cfg.setSni(v);
                        else if (k.equals("flow")) cfg.setFlow(v);
                        else if (k.equals("security")) cfg.setSecurity(v);
                        else if (k.equals("path")) cfg.setPath(v);
                        else if (k.equals("encryption")) cfg.setEncryption(v);
                        else if (k.equals("host")) cfg.setHost(v);
                    }
                }
            }

            if (TextUtils.isEmpty(name)) {
                name = "VLESS · " + cfg.getAddress();
            }
            cfg.setName(name);
            if (TextUtils.isEmpty(cfg.getSni()) && !TextUtils.isEmpty(cfg.getAddress())) {
                cfg.setSni(cfg.getAddress());
            }
            return cfg.isValid() ? cfg : null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static V2RayConfig parseVmessUri(String uri) {
        try {
            String base64Json = uri.substring(8);
            byte[] data = Base64.decode(base64Json, Base64.DEFAULT);
            String jsonStr = new String(data, StandardCharsets.UTF_8);
            JSONObject obj = new JSONObject(jsonStr);

            V2RayConfig cfg = new V2RayConfig();
            cfg.setProtocol(V2RayProtocol.VMESS);
            cfg.setName(obj.optString("ps", "VMess Profile"));
            cfg.setAddress(obj.optString("add", ""));
            cfg.setPort(obj.optInt("port", 443));
            cfg.setUuid(obj.optString("id", ""));
            cfg.setSecurity(obj.optString("tls", "").equals("tls") ? "tls" : "none");
            cfg.setSni(obj.optString("sni", obj.optString("host", "")));
            cfg.setPath(obj.optString("path", ""));
            cfg.setHost(obj.optString("host", ""));
            return cfg.isValid() ? cfg : null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public boolean isValid() {
        return !TextUtils.isEmpty(address) && port > 0 && port <= 65535 && !TextUtils.isEmpty(uuid);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public V2RayProtocol getProtocol() { return protocol; }
    public void setProtocol(V2RayProtocol protocol) { this.protocol = protocol; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address == null ? "" : address.trim(); }
    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid == null ? "" : uuid.trim(); }
    public String getFlow() { return flow; }
    public void setFlow(String flow) { this.flow = flow == null ? "" : flow.trim(); }
    public String getEncryption() { return encryption; }
    public void setEncryption(String encryption) { this.encryption = encryption == null ? "none" : encryption.trim(); }
    public String getSecurity() { return security; }
    public void setSecurity(String security) { this.security = security == null ? "tls" : security.trim(); }
    public String getSni() { return sni; }
    public void setSni(String sni) { this.sni = sni == null ? "" : sni.trim(); }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path == null ? "" : path.trim(); }
    public String getHost() { return host; }
    public void setHost(String host) { this.host = host == null ? "" : host.trim(); }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public String getEndpointSummary() {
        return protocol.getDisplayName() + " · " + address + ":" + port;
    }
}
