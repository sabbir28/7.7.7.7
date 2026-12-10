package com.mashvpn.riotech.proxy;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Configuration model and persistence for Custom SNI (Server Name Indication).
 */
public final class SniConfig {

    private static final String PREFS_NAME = "SevenSniConfig";
    private static final String KEY_ENABLED = "sni_enabled";
    private static final String KEY_HOSTNAME = "sni_hostname";

    private final boolean enabled;
    private final String hostname;

    public SniConfig(boolean enabled, String hostname) {
        this.enabled = enabled;
        this.hostname = hostname == null ? "" : hostname.trim();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getHostname() {
        return hostname;
    }

    public boolean isValid() {
        if (!enabled) {
            return true;
        }
        return hostname.matches("(?i)^[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?$")
                && hostname.length() <= 253
                && !hostname.contains("..");
    }

    public static void save(Context context, SniConfig config) {
        if (context == null || config == null) return;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_ENABLED, config.isEnabled())
                .putString(KEY_HOSTNAME, config.getHostname())
                .apply();
    }

    public static SniConfig load(Context context) {
        if (context == null) return new SniConfig(false, "");
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return new SniConfig(
                prefs.getBoolean(KEY_ENABLED, false),
                prefs.getString(KEY_HOSTNAME, "")
        );
    }
}

