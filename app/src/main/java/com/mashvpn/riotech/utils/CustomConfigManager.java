package com.mashvpn.riotech.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.TextUtils;

import com.mashvpn.riotech.model.CustomConfig;
import com.mashvpn.riotech.proxy.ProxyConfig;
import com.mashvpn.riotech.proxy.ProxyType;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import de.blinkt.openvpn.VpnProfile;
import de.blinkt.openvpn.core.ConfigParser;

public class CustomConfigManager {

    private static final String PREFS_NAME = "SevenCustomConfigs";
    private static final String KEY_CONFIGS = "configs_json";
    private static final int MAX_CONFIG_BYTES = 1024 * 1024; // 1 MB safety cap

    private final SharedPreferences prefs;

    public static class ValidationResult {
        public final boolean valid;
        public final String errorMessage;
        public final String endpointSummary;
        public final boolean requiresAuth;

        public ValidationResult(boolean valid, String errorMessage, String endpointSummary, boolean requiresAuth) {
            this.valid = valid;
            this.errorMessage = errorMessage;
            this.endpointSummary = endpointSummary;
            this.requiresAuth = requiresAuth;
        }
    }

    public CustomConfigManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<CustomConfig> getAll() {
        List<CustomConfig> list = new ArrayList<>();
        String raw = prefs.getString(KEY_CONFIGS, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                list.add(new CustomConfig(
                        obj.optString("id"),
                        obj.optString("name"),
                        obj.optString("ovpnContent"),
                        obj.optString("username"),
                        obj.optString("password"),
                        obj.optString("endpoint"),
                        obj.optBoolean("requiresAuth", false),
                        obj.optString("sniHost", ""),
                        obj.optLong("createdAt", System.currentTimeMillis())
                ));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        Collections.sort(list, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
        return list;
    }

    public void save(CustomConfig config) {
        if (config == null) return;
        List<CustomConfig> list = getAll();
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
        List<CustomConfig> list = getAll();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (id.equals(list.get(i).getId())) {
                list.remove(i);
            }
        }
        persist(list);
    }

    private void persist(List<CustomConfig> list) {
        JSONArray array = new JSONArray();
        for (CustomConfig cfg : list) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", cfg.getId());
                obj.put("name", cfg.getName());
                obj.put("ovpnContent", cfg.getOvpnContent());
                obj.put("username", cfg.getUsername());
                obj.put("password", cfg.getPassword());
                obj.put("endpoint", cfg.getEndpoint());
                obj.put("requiresAuth", cfg.isRequiresAuth());
                obj.put("sniHost", cfg.getSniHost());
                obj.put("createdAt", cfg.getCreatedAt());
                array.put(obj);
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        prefs.edit().putString(KEY_CONFIGS, array.toString()).apply();
    }

    public static ValidationResult validateOvpnConfig(Context context, String ovpnContent) {
        if (TextUtils.isEmpty(ovpnContent) || ovpnContent.trim().isEmpty()) {
            return new ValidationResult(false, "OpenVPN configuration cannot be empty.", "", false);
        }

        String normalized = prepareOvpnConfig(ovpnContent);
        String endpoint = extractEndpointSummary(normalized);
        boolean needsAuth = requiresAuth(normalized);

        try {
            ConfigParser parser = new ConfigParser();
            parser.parseConfig(new StringReader(normalized));
            VpnProfile profile = parser.convertProfile();
            int checkResult = profile.checkProfile(context);
            if (checkResult != de.blinkt.openvpn.R.string.no_error_found) {
                String msg = context.getString(checkResult);
                return new ValidationResult(false, msg, endpoint, needsAuth);
            }
            return new ValidationResult(true, "", endpoint, needsAuth);
        } catch (ConfigParser.ConfigParseError e) {
            return new ValidationResult(false, "Config parse error: " + e.getMessage(), endpoint, needsAuth);
        } catch (IOException e) {
            return new ValidationResult(false, "Failed to read config: " + e.getMessage(), endpoint, needsAuth);
        } catch (Exception e) {
            return new ValidationResult(false, "Invalid OpenVPN config: " + e.getMessage(), endpoint, needsAuth);
        }
    }

    /**
     * Normalizes an .ovpn configuration for Android OpenVPN (e.g. VPNGate configs):
     * - Normalizes line endings
     * - Strips Windows-only directives (route-method, route-delay, block-outside-dns, register-dns)
     * - Strips `data-ciphers` and `data-ciphers-fallback` which are unrecognized by the bundled
     *   OpenVPN 2.5_master binary (the `cipher` directive is preserved).
     */
    public static String prepareOvpnConfig(String ovpnContent) {
        if (TextUtils.isEmpty(ovpnContent)) return "";
        String[] lines = ovpnContent.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        StringBuilder out = new StringBuilder();

        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith(";")) {
                String lower = trimmed.toLowerCase(Locale.US);
                if (lower.startsWith("route-method ") || lower.equals("route-method")
                        || lower.startsWith("route-delay ") || lower.equals("route-delay")
                        || lower.equals("block-outside-dns")
                        || lower.equals("register-dns")
                        || lower.startsWith("win-sys ")
                        || lower.startsWith("data-ciphers ") || lower.equals("data-ciphers")
                        || lower.startsWith("data-ciphers-fallback ") || lower.equals("data-ciphers-fallback")) {
                    continue;
                }
            }
            out.append(rawLine).append("\n");
        }

        return out.toString().trim();
    }

    /**
     * Appends OpenVPN proxy directives when an active ProxyConfig is selected.
     */
    public static String applyProxyToOvpn(String ovpnContent, ProxyConfig proxy) {
        if (TextUtils.isEmpty(ovpnContent) || proxy == null || !proxy.isValid()) {
            return ovpnContent;
        }
        StringBuilder sb = new StringBuilder(ovpnContent.trim()).append("\n");
        if (proxy.getType() == ProxyType.SOCKS4 || proxy.getType() == ProxyType.SOCKS5) {
            sb.append("socks-proxy ").append(proxy.getHost()).append(" ").append(proxy.getPort()).append("\n");
        } else {
            sb.append("http-proxy ").append(proxy.getHost()).append(" ").append(proxy.getPort()).append("\n");
            sb.append("http-proxy-retry\n");
            if (proxy.hasAuth()) {
                sb.append("http-proxy-option CUSTOM-HEADER Proxy-Authorization \"")
                        .append(proxy.toBasicAuthHeader())
                        .append("\"\n");
            }
            if (proxy.isUseSni()) {
                sb.append("http-proxy-option CUSTOM-HEADER Host \"")
                        .append(proxy.getSni())
                        .append("\"\n");
            }
        }
        return sb.toString().trim();
    }

    public static String[] extractRemoteHostPort(String ovpn) {
        if (TextUtils.isEmpty(ovpn)) return null;
        for (String rawLine : ovpn.replace("\r\n", "\n").split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length >= 3 && "remote".equalsIgnoreCase(parts[0])) {
                return new String[]{parts[1], parts[2]};
            }
        }
        return null;
    }

    public static String applySniToOvpn(String ovpnContent, String sniHost) {
        if (TextUtils.isEmpty(ovpnContent) || TextUtils.isEmpty(sniHost)) {
            return ovpnContent;
        }
        String[] endpoint = extractRemoteHostPort(ovpnContent);
        if (endpoint == null) return ovpnContent;

        String remoteHost = endpoint[0];
        String remotePort = endpoint[1];

        StringBuilder sb = new StringBuilder(ovpnContent.trim()).append("\n");
        sb.append("http-proxy ").append(remoteHost).append(" ").append(remotePort).append("\n");
        sb.append("http-proxy-retry\n");
        sb.append("http-proxy-option CUSTOM-HEADER Host \"").append(sniHost).append("\"\n");
        sb.append("http-proxy-option CUSTOM-HEADER X-Online-Host \"").append(sniHost).append("\"\n");
        return sb.toString().trim();
    }

    public static String extractEndpointSummary(String ovpnContent) {
        if (TextUtils.isEmpty(ovpnContent)) return "Custom OpenVPN";
        String host = null;
        String port = null;
        String proto = null;

        String[] lines = ovpnContent.replace("\r\n", "\n").split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length >= 2 && "remote".equalsIgnoreCase(parts[0]) && host == null) {
                host = parts[1];
                if (parts.length >= 3) port = parts[2];
                if (parts.length >= 4) proto = parts[3];
            } else if (parts.length >= 2 && "proto".equalsIgnoreCase(parts[0]) && proto == null) {
                proto = parts[1];
            }
        }

        if (TextUtils.isEmpty(host)) {
            return "Custom OpenVPN";
        }
        StringBuilder sb = new StringBuilder(host);
        if (!TextUtils.isEmpty(port)) {
            sb.append(":").append(port);
        }
        if (!TextUtils.isEmpty(proto)) {
            sb.append(" · ").append(proto.toUpperCase(Locale.US));
        }
        return sb.toString();
    }

    public static boolean requiresAuth(String ovpnContent) {
        if (TextUtils.isEmpty(ovpnContent)) return false;
        String[] lines = ovpnContent.replace("\r\n", "\n").split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim().toLowerCase(Locale.US);
            if (line.startsWith("#") || line.startsWith(";")) continue;
            if (line.startsWith("auth-user-pass")) {
                return true;
            }
        }
        return false;
    }

    public static String extractNameFromFilename(String filename) {
        if (TextUtils.isEmpty(filename)) return "Custom VPN";
        String clean = filename.trim();
        int slash = Math.max(clean.lastIndexOf('/'), clean.lastIndexOf('\\'));
        if (slash >= 0 && slash < clean.length() - 1) {
            clean = clean.substring(slash + 1);
        }
        if (clean.toLowerCase(Locale.US).endsWith(".ovpn")) {
            clean = clean.substring(0, clean.length() - 5);
        } else if (clean.toLowerCase(Locale.US).endsWith(".conf")) {
            clean = clean.substring(0, clean.length() - 5);
        }
        return clean.isEmpty() ? "Custom VPN" : clean;
    }

    public static String resolveDisplayName(Context context, Uri uri) {
        if (uri == null) return "Custom VPN";
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    return extractNameFromFilename(cursor.getString(idx));
                }
            }
        } catch (Exception ignored) {
        }
        return extractNameFromFilename(uri.getLastPathSegment());
    }

    public static String readTextFromUri(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) {
                throw new IOException("Unable to open selected file.");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buffer = new char[4096];
            int total = 0;
            int read;
            while ((read = reader.read(buffer)) != -1) {
                total += read;
                if (total > MAX_CONFIG_BYTES) {
                    throw new IOException("Selected file is too large for an .ovpn configuration.");
                }
                sb.append(buffer, 0, read);
            }
            return sb.toString();
        }
    }
}
