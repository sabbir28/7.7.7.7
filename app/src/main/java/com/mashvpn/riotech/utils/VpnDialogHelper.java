package com.mashvpn.riotech.utils;

import android.content.Context;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.mashvpn.riotech.proxy.ProxyConfig;
import com.mashvpn.riotech.proxy.ProxyManager;
import com.mashvpn.riotech.proxy.ProxyType;
import com.mashvpn.riotech.proxy.SniConfig;

import java.util.List;
import java.util.UUID;

/**
 * Utility helper for displaying VPN proxy configuration and SNI settings dialogs,
 * separating UI dialog management cleanly from Fragments (Clean Architecture / SRP).
 */
public class VpnDialogHelper {

    public interface ProxySelectionListener {
        void onProxySelected(ProxyConfig proxy);
        void onProxyCleared();
    }

    public static void showProxyConfigDialog(Context context, ProxySelectionListener listener) {
        if (context == null) return;
        ProxyManager proxyManager = new ProxyManager(context);
        List<ProxyConfig> allProxies = proxyManager.getAll();
        if (allProxies.isEmpty()) {
            showAddEditProxyDialog(context, null, listener);
            return;
        }

        String activeId = proxyManager.getActiveProxyId();
        String[] items = new String[allProxies.size()];
        int checked = -1;
        for (int i = 0; i < allProxies.size(); i++) {
            ProxyConfig p = allProxies.get(i);
            items[i] = (TextUtils.isEmpty(p.getName()) ? "Proxy" : p.getName()) + "\n" + p.getEndpointSummary();
            if (p.getId().equals(activeId)) {
                checked = i;
            }
        }

        new AlertDialog.Builder(context)
                .setTitle("Proxy Profiles")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    ProxyConfig selected = allProxies.get(which);
                    proxyManager.setActiveProxyId(selected.getId());
                    if (listener != null) listener.onProxySelected(selected);
                    d.dismiss();
                    Toast.makeText(context, "Selected: " + selected.getEndpointSummary(), Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("+ Add New", (d, w) -> showAddEditProxyDialog(context, null, listener))
                .setNeutralButton("SNI Settings", (d, w) -> showSniConfigDialog(context))
                .setNegativeButton("Turn Off", (d, w) -> {
                    proxyManager.setActiveProxyId("");
                    if (listener != null) listener.onProxyCleared();
                    Toast.makeText(context, "Switched to OpenVPN mode", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    public static void showSniConfigDialog(Context context) {
        if (context == null) return;
        SniConfig currentSni = SniConfig.load(context);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        android.widget.CheckBox enableCb = new android.widget.CheckBox(context);
        enableCb.setText("Enable Global Custom SNI");
        enableCb.setChecked(currentSni.isEnabled());
        container.addView(enableCb);

        EditText hostEt = new EditText(context);
        hostEt.setHint("SNI Hostname (e.g. bug.host.com)");
        hostEt.setText(currentSni.getHostname());
        container.addView(hostEt);

        new AlertDialog.Builder(context)
                .setTitle("Custom SNI Settings")
                .setView(container)
                .setPositiveButton("Save", (d, w) -> {
                    boolean enabled = enableCb.isChecked();
                    String hostname = hostEt.getText().toString().trim();
                    SniConfig newConfig = new SniConfig(enabled, hostname);
                    if (enabled && !newConfig.isValid()) {
                        Toast.makeText(context, "Invalid SNI hostname format", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SniConfig.save(context, newConfig);
                    Toast.makeText(context, enabled ? "SNI enabled: " + hostname : "SNI disabled", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void showAddEditProxyDialog(Context context, ProxyConfig existing, ProxySelectionListener listener) {
        if (context == null) return;
        ProxyManager proxyManager = new ProxyManager(context);

        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        ScrollView scrollView = new ScrollView(context);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        scrollView.addView(container);

        Spinner typeSpinner = new Spinner(context);
        ProxyType[] types = ProxyType.values();
        String[] typeNames = new String[types.length];
        int selectedIdx = 0;
        for (int i = 0; i < types.length; i++) {
            typeNames[i] = types[i].getDisplayName();
            if (existing != null && existing.getType() == types[i]) {
                selectedIdx = i;
            }
        }
        typeSpinner.setAdapter(new android.widget.ArrayAdapter<>(
                context, android.R.layout.simple_spinner_dropdown_item, typeNames));
        typeSpinner.setSelection(selectedIdx);
        container.addView(typeSpinner);

        EditText nameEt = new EditText(context);
        nameEt.setHint("Profile Name (e.g. My Proxy)");
        if (existing != null) nameEt.setText(existing.getName());
        container.addView(nameEt);

        EditText hostEt = new EditText(context);
        hostEt.setHint("Proxy Host / IP");
        if (existing != null) hostEt.setText(existing.getHost());
        container.addView(hostEt);

        EditText portEt = new EditText(context);
        portEt.setHint("Port (e.g. 8080 or 1080)");
        portEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (existing != null) portEt.setText(String.valueOf(existing.getPort()));
        container.addView(portEt);

        EditText userEt = new EditText(context);
        userEt.setHint("Username (optional)");
        if (existing != null) userEt.setText(existing.getUsername());
        container.addView(userEt);

        EditText passEt = new EditText(context);
        passEt.setHint("Password (optional)");
        passEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (existing != null) passEt.setText(existing.getPassword());
        container.addView(passEt);

        EditText sniEt = new EditText(context);
        sniEt.setHint("SNI Host (optional)");
        if (existing != null) sniEt.setText(existing.getSni());
        container.addView(sniEt);

        EditText payloadEt = new EditText(context);
        payloadEt.setHint("Custom Payload (optional, e.g. GET / HTTP/1.1[crlf]Host: [host][crlf][crlf])");
        payloadEt.setMinLines(2);
        if (existing != null) payloadEt.setText(existing.getCustomPayload());
        container.addView(payloadEt);

        new AlertDialog.Builder(context)
                .setTitle("Proxy Profile Settings")
                .setView(scrollView)
                .setPositiveButton("Save & Use", (d, w) -> {
                    String host = hostEt.getText().toString().trim();
                    int port = 0;
                    try {
                        port = Integer.parseInt(portEt.getText().toString().trim());
                    } catch (NumberFormatException ignored) {
                    }
                    ProxyType type = types[typeSpinner.getSelectedItemPosition()];
                    String profileName = nameEt.getText().toString().trim();
                    if (TextUtils.isEmpty(profileName)) {
                        profileName = type.getDisplayName() + " Proxy";
                    }
                    String sni = sniEt.getText().toString().trim();
                    String payload = payloadEt.getText().toString();
                    String id = existing != null ? existing.getId() : UUID.randomUUID().toString();
                    ProxyConfig cfg = new ProxyConfig(
                            id,
                            profileName,
                            type,
                            host,
                            port,
                            userEt.getText().toString(),
                            passEt.getText().toString(),
                            sni,
                            !TextUtils.isEmpty(sni),
                            payload,
                            !TextUtils.isEmpty(payload),
                            System.currentTimeMillis()
                    );
                    if (!cfg.isValid()) {
                        Toast.makeText(context, "Invalid proxy host or port", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    proxyManager.save(cfg);
                    proxyManager.setActiveProxyId(cfg.getId());
                    if (listener != null) listener.onProxySelected(cfg);
                    Toast.makeText(context, "Proxy profile saved & active", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
