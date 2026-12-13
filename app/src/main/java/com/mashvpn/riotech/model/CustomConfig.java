package com.mashvpn.riotech.model;

import android.text.TextUtils;

import java.util.UUID;

public class CustomConfig {

    private String id;
    private String name;
    private String ovpnContent;
    private String username;
    private String password;
    private String endpoint;
    private boolean requiresAuth;
    private String sniHost;
    private long createdAt;

    public CustomConfig() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = System.currentTimeMillis();
    }

    public CustomConfig(String id, String name, String ovpnContent, String username,
                        String password, String endpoint, boolean requiresAuth, String sniHost, long createdAt) {
        this.id = TextUtils.isEmpty(id) ? UUID.randomUUID().toString() : id;
        this.name = name;
        this.ovpnContent = ovpnContent;
        this.username = username;
        this.password = password;
        this.endpoint = endpoint;
        this.requiresAuth = requiresAuth;
        this.sniHost = sniHost == null ? "" : sniHost.trim();
        this.createdAt = createdAt > 0 ? createdAt : System.currentTimeMillis();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getOvpnContent() {
        return ovpnContent;
    }

    public void setOvpnContent(String ovpnContent) {
        this.ovpnContent = ovpnContent;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public boolean isRequiresAuth() {
        return requiresAuth;
    }

    public void setRequiresAuth(boolean requiresAuth) {
        this.requiresAuth = requiresAuth;
    }

    public String getSniHost() {
        return sniHost;
    }

    public void setSniHost(String sniHost) {
        this.sniHost = sniHost == null ? "" : sniHost.trim();
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public Server toServer() {
        Server server = new Server(
                TextUtils.isEmpty(name) ? "Custom VPN" : name,
                "",
                ovpnContent,
                username == null ? "" : username,
                password == null ? "" : password,
                true,
                id,
                endpoint
        );
        server.setSniHost(sniHost);
        return server;
    }
}
