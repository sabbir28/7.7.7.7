package com.mashvpn.riotech.v2ray;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class V2RayManager {
    private static final String PREFS_NAME = "SevenV2RayConfigs";
    private static final String KEY_CONFIGS = "v2ray_configs_json";
    private static final String KEY_ACTIVE_ID = "active_v2ray_id";

    private final SharedPreferences prefs;

    public V2RayManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<V2RayConfig> getAll() {
        List<V2RayConfig> list = new ArrayList<>();
        String raw = prefs.getString(KEY_CONFIGS, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                list.add(new V2RayConfig(
                        obj.optString("id"),
                        obj.optString("name"),
                        V2RayProtocol.fromString(obj.optString("protocol")),
                        obj.optString("address"),
                        obj.optInt("port", 443),
                        obj.optString("uuid"),
                        obj.optString("flow"),
                        obj.optString("encryption", "none"),
                        obj.optString("security", "tls"),
                        obj.optString("sni"),
                        obj.optString("path"),
                        obj.optString("host"),
                        obj.optLong("createdAt", System.currentTimeMillis())
                ));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        Collections.sort(list, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
        return list;
    }

    public void save(V2RayConfig config) {
        if (config == null || !config.isValid()) return;
        List<V2RayConfig> list = getAll();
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
        List<V2RayConfig> list = getAll();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (id.equals(list.get(i).getId())) {
                list.remove(i);
            }
        }
        if (id.equals(getActiveId())) {
            setActiveId(null);
        }
        persist(list);
    }

    public void setActiveId(String id) {
        prefs.edit().putString(KEY_ACTIVE_ID, id == null ? "" : id).apply();
    }

    public String getActiveId() {
        return prefs.getString(KEY_ACTIVE_ID, "");
    }

    public V2RayConfig getActiveConfig() {
        String activeId = getActiveId();
        if (TextUtils.isEmpty(activeId)) return null;
        for (V2RayConfig cfg : getAll()) {
            if (activeId.equals(cfg.getId())) {
                return cfg;
            }
        }
        return null;
    }

    private void persist(List<V2RayConfig> list) {
        JSONArray array = new JSONArray();
        for (V2RayConfig cfg : list) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", cfg.getId());
                obj.put("name", cfg.getName());
                obj.put("protocol", cfg.getProtocol().name());
                obj.put("address", cfg.getAddress());
                obj.put("port", cfg.getPort());
                obj.put("uuid", cfg.getUuid());
                obj.put("flow", cfg.getFlow());
                obj.put("encryption", cfg.getEncryption());
                obj.put("security", cfg.getSecurity());
                obj.put("sni", cfg.getSni());
                obj.put("path", cfg.getPath());
                obj.put("host", cfg.getHost());
                obj.put("createdAt", cfg.getCreatedAt());
                array.put(obj);
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        prefs.edit().putString(KEY_CONFIGS, array.toString()).apply();
    }
}
