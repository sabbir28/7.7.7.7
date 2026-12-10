package com.mashvpn.riotech.proxy;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages saved proxy configurations and active proxy selection.
 */
public class ProxyManager {

    private static final String PREFS_NAME = "SevenProxyConfigs";
    private static final String KEY_PROXIES = "proxies_json";
    private static final String KEY_ACTIVE_PROXY_ID = "active_proxy_id";

    private final SharedPreferences prefs;

    public ProxyManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<ProxyConfig> getAll() {
        List<ProxyConfig> list = new ArrayList<>();
        String raw = prefs.getString(KEY_PROXIES, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                list.add(new ProxyConfig(
                        obj.optString("id"),
                        obj.optString("name"),
                        ProxyType.fromString(obj.optString("type")),
                        obj.optString("host"),
                        obj.optInt("port", 1080),
                        obj.optString("username"),
                        obj.optString("password"),
                        obj.optString("sni"),
                        obj.optBoolean("useSni", false),
                        obj.optString("customPayload"),
                        obj.optBoolean("usePayload", false),
                        obj.optLong("createdAt", System.currentTimeMillis())
                ));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        Collections.sort(list, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
        return list;
    }

    public void save(ProxyConfig config) {
        if (config == null || !config.isValid()) return;
        List<ProxyConfig> list = getAll();
        boolean updated = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(config.getId())) {
                list.set(i, config);
                updated = true;
                break;
            }
        }
        if (!updated) {
            list.add(0, config);
        }
        persist(list);
    }

    public void delete(String id) {
        if (TextUtils.isEmpty(id)) return;
        List<ProxyConfig> list = getAll();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (id.equals(list.get(i).getId())) {
                list.remove(i);
            }
        }
        if (id.equals(getActiveProxyId())) {
            setActiveProxyId(null);
        }
        persist(list);
    }

    public void setActiveProxyId(String id) {
        prefs.edit().putString(KEY_ACTIVE_PROXY_ID, id == null ? "" : id).apply();
    }

    public String getActiveProxyId() {
        return prefs.getString(KEY_ACTIVE_PROXY_ID, "");
    }

    public ProxyConfig getActiveProxy() {
        String activeId = getActiveProxyId();
        if (TextUtils.isEmpty(activeId)) return null;
        for (ProxyConfig cfg : getAll()) {
            if (activeId.equals(cfg.getId())) {
                return cfg;
            }
        }
        return null;
    }

    private void persist(List<ProxyConfig> list) {
        JSONArray array = new JSONArray();
        for (ProxyConfig cfg : list) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", cfg.getId());
                obj.put("name", cfg.getName());
                obj.put("type", cfg.getType().name());
                obj.put("host", cfg.getHost());
                obj.put("port", cfg.getPort());
                obj.put("username", cfg.getUsername());
                obj.put("password", cfg.getPassword());
                obj.put("sni", cfg.getSni());
                obj.put("useSni", cfg.isUseSni());
                obj.put("customPayload", cfg.getCustomPayload());
                obj.put("usePayload", cfg.isUsePayload());
                obj.put("createdAt", cfg.getCreatedAt());
                array.put(obj);
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        prefs.edit().putString(KEY_PROXIES, array.toString()).apply();
    }
}

