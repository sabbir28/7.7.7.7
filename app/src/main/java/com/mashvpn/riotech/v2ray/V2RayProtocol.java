package com.mashvpn.riotech.v2ray;

public enum V2RayProtocol {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks");

    private final String displayName;

    V2RayProtocol(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static V2RayProtocol fromString(String value) {
        if (value == null) return VLESS;
        for (V2RayProtocol p : values()) {
            if (p.name().equalsIgnoreCase(value.trim()) || p.displayName.equalsIgnoreCase(value.trim())) {
                return p;
            }
        }
        return VLESS;
    }
}
