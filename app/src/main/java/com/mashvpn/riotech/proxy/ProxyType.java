package com.mashvpn.riotech.proxy;

/**
 * Supported proxy protocols that can be used for VPN/tunneling connections.
 */
public enum ProxyType {
    HTTP("HTTP"),
    HTTPS("HTTPS"),
    SOCKS4("SOCKS4"),
    SOCKS5("SOCKS5");

    private final String displayName;

    ProxyType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static ProxyType fromString(String value) {
        if (value == null) return SOCKS5;
        for (ProxyType type : values()) {
            if (type.name().equalsIgnoreCase(value.trim())) {
                return type;
            }
        }
        return SOCKS5;
    }
}

