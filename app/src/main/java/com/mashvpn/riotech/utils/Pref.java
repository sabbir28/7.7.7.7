package com.mashvpn.riotech.utils;

import static android.content.Context.MODE_PRIVATE;

import android.content.Context;
import android.content.SharedPreferences;

import com.mashvpn.riotech.model.Server;

public class Pref {

    private static final String APP_PREFS_NAME = "SevenVpnPreference";

    private final SharedPreferences mPreference;
    private final SharedPreferences.Editor mPrefEditor;

    private static final String SERVER_COUNTRY = "server_country";
    private static final String SERVER_FLAG = "server_flag";
    private static final String SERVER_OVPN = "server_ovpn";
    private static final String SERVER_OVPN_USER = "server_ovpn_user";
    private static final String SERVER_OVPN_PASSWORD = "server_ovpn_password";
    private static final String SERVER_IS_CUSTOM = "server_is_custom";
    private static final String SERVER_CUSTOM_ID = "server_custom_id";
    private static final String SERVER_ENDPOINT = "server_endpoint";

    public Pref(Context context) {
        this.mPreference = context.getSharedPreferences(APP_PREFS_NAME, MODE_PRIVATE);
        this.mPrefEditor = mPreference.edit();
    }

    public void saveServer(Server server) {
        if (server == null) return;
        mPrefEditor.putString(SERVER_COUNTRY, server.getCountry());
        mPrefEditor.putString(SERVER_FLAG, server.getFlagUrl());
        mPrefEditor.putString(SERVER_OVPN, server.getOvpn());
        mPrefEditor.putString(SERVER_OVPN_USER, server.getOvpnUserName());
        mPrefEditor.putString(SERVER_OVPN_PASSWORD, server.getOvpnUserPassword());
        mPrefEditor.putBoolean(SERVER_IS_CUSTOM, server.isCustom());
        mPrefEditor.putString(SERVER_CUSTOM_ID, server.getCustomId());
        mPrefEditor.putString(SERVER_ENDPOINT, server.getEndpoint());
        mPrefEditor.apply();
    }

    public Server getServer() {
        return new Server(
                mPreference.getString(SERVER_COUNTRY, "7.7.7.7 Auto"),
                mPreference.getString(SERVER_FLAG, ""),
                mPreference.getString(SERVER_OVPN, ""),
                mPreference.getString(SERVER_OVPN_USER, ""),
                mPreference.getString(SERVER_OVPN_PASSWORD, ""),
                mPreference.getBoolean(SERVER_IS_CUSTOM, false),
                mPreference.getString(SERVER_CUSTOM_ID, ""),
                mPreference.getString(SERVER_ENDPOINT, "")
        );
    }

    public boolean isCustomActive() {
        return mPreference.getBoolean(SERVER_IS_CUSTOM, false);
    }
}
