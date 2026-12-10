package com.mashvpn.riotech.utils;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches public IP and ISP/Geo details from an open IP info endpoint after VPN connects.
 */
public class IpInfoFetcher {

    public static class IpInfo {
        public final String ip;
        public final String country;
        public final String region;
        public final String city;
        public final String isp;
        public final String org;
        public final String asn;
        public final String timezone;

        public IpInfo(String ip, String country, String region, String city,
                      String isp, String org, String asn, String timezone) {
            this.ip = ip;
            this.country = country;
            this.region = region;
            this.city = city;
            this.isp = isp;
            this.org = org;
            this.asn = asn;
            this.timezone = timezone;
        }

        public String formatSummary() {
            StringBuilder sb = new StringBuilder();
            if (!TextUtils.isEmpty(ip)) sb.append("IP: ").append(ip);
            if (!TextUtils.isEmpty(isp)) sb.append("\nISP: ").append(isp);
            if (!TextUtils.isEmpty(org) && !org.equals(isp)) sb.append(" (").append(org).append(")");
            if (!TextUtils.isEmpty(asn)) sb.append("\nASN: ").append(asn);
            if (!TextUtils.isEmpty(city) || !TextUtils.isEmpty(country)) {
                sb.append("\nLocation: ");
                if (!TextUtils.isEmpty(city)) sb.append(city).append(", ");
                if (!TextUtils.isEmpty(region)) sb.append(region).append(", ");
                sb.append(country);
            }
            if (!TextUtils.isEmpty(timezone)) sb.append("\nTimezone: ").append(timezone);
            return sb.toString().trim();
        }
    }

    public interface Callback {
        void onResult(IpInfo info);
        void onError(String error);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public static void fetch(Callback callback) {
        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://ipwho.is/");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestMethod("GET");

                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    postError(callback, "HTTP " + code);
                    return;
                }

                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }

                JSONObject json = new JSONObject(sb.toString());
                if (!json.optBoolean("success", true)) {
                    postError(callback, json.optString("message", "Failed to fetch IP info"));
                    return;
                }

                JSONObject connection = json.optJSONObject("connection");
                JSONObject tz = json.optJSONObject("timezone");

                String ip = json.optString("ip", "");
                String country = json.optString("country", "");
                String region = json.optString("region", "");
                String city = json.optString("city", "");
                String isp = connection != null ? connection.optString("isp", "") : "";
                String org = connection != null ? connection.optString("org", "") : "";
                String asn = connection != null && connection.has("asn")
                        ? "AS" + connection.optInt("asn") : "";
                String timezone = tz != null ? tz.optString("id", "") : "";

                IpInfo info = new IpInfo(ip, country, region, city, isp, org, asn, timezone);
                MAIN_HANDLER.post(() -> {
                    if (callback != null) callback.onResult(info);
                });
            } catch (Exception e) {
                postError(callback, e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void postError(Callback callback, String error) {
        MAIN_HANDLER.post(() -> {
            if (callback != null) callback.onError(error == null ? "Unknown error" : error);
        });
    }
}

