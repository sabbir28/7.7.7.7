package com.mashvpn.riotech.activity;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.adapter.CustomConfigAdapter;
import com.mashvpn.riotech.model.CustomConfig;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.CustomConfigManager;
import com.mashvpn.riotech.utils.Pref;
import com.mashvpn.riotech.utils.Utils;

import java.util.List;

public class CustomConfigActivity extends AppCompatActivity implements CustomConfigAdapter.OnConfigActionListener {

    private CustomConfigManager configManager;
    private Pref pref;
    private CustomConfigAdapter adapter;
    private RecyclerView recyclerView;
    private View emptyState;

    private final ActivityResultLauncher<String[]> openOvpnFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handlePickedFile);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_custom_config);

        Utils.setTools(getString(R.string.custom_configs_screen_title), this);

        configManager = new CustomConfigManager(this);
        pref = new Pref(this);

        recyclerView = findViewById(R.id.recyclerCustomConfigs);
        emptyState = findViewById(R.id.emptyCustomState);

        adapter = new CustomConfigAdapter(this);
        adapter.setListener(this);
        recyclerView.setAdapter(adapter);

        MaterialButton btnImport = findViewById(R.id.btnImportFile);
        MaterialButton btnPaste = findViewById(R.id.btnPasteConfig);
        MaterialButton btnAddProxy = findViewById(R.id.btnAddProxy);
        MaterialButton btnSniSettings = findViewById(R.id.btnSniSettings);
        MaterialButton btnTutorial = findViewById(R.id.btnTutorial);
        MaterialButton btnV2Ray = findViewById(R.id.btnOpenV2RayScreen);

        btnImport.setOnClickListener(v -> openOvpnFileLauncher.launch(new String[]{"*/*"}));
        btnPaste.setOnClickListener(v -> showEditorDialog(null, null, null));
        if (btnAddProxy != null) {
            btnAddProxy.setOnClickListener(v -> showAddProxyDialog());
        }
        if (btnSniSettings != null) {
            btnSniSettings.setOnClickListener(v -> {
                startActivity(new Intent(this, SniAnalyzerActivity.class));
            });
            btnSniSettings.setOnLongClickListener(v -> {
                showSniConfigDialog();
                return true;
            });
        }
        if (btnTutorial != null) {
            btnTutorial.setOnClickListener(v -> {
                startActivity(new Intent(this, TutorialActivity.class));
            });
        }
        if (btnV2Ray != null) {
            btnV2Ray.setOnClickListener(v -> {
                startActivity(new Intent(this, V2RayConfigActivity.class));
            });
        }

        refreshList();
    }

    private void showAddProxyDialog() {
        com.mashvpn.riotech.proxy.ProxyManager proxyManager =
                new com.mashvpn.riotech.proxy.ProxyManager(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        scrollView.addView(container);

        android.widget.Spinner typeSpinner = new android.widget.Spinner(this);
        com.mashvpn.riotech.proxy.ProxyType[] types = com.mashvpn.riotech.proxy.ProxyType.values();
        String[] typeNames = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            typeNames[i] = types[i].getDisplayName();
        }
        typeSpinner.setAdapter(new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, typeNames));
        container.addView(typeSpinner);

        android.widget.EditText nameEt = new android.widget.EditText(this);
        nameEt.setHint("Profile Name (e.g. My SOCKS5)");
        container.addView(nameEt);

        android.widget.EditText hostEt = new android.widget.EditText(this);
        hostEt.setHint("Proxy Host / IP");
        container.addView(hostEt);

        android.widget.EditText portEt = new android.widget.EditText(this);
        portEt.setHint("Port (e.g. 1080 or 8080)");
        portEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        container.addView(portEt);

        android.widget.EditText userEt = new android.widget.EditText(this);
        userEt.setHint("Username (optional)");
        container.addView(userEt);

        android.widget.EditText passEt = new android.widget.EditText(this);
        passEt.setHint("Password (optional)");
        passEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(passEt);

        android.widget.EditText sniEt = new android.widget.EditText(this);
        sniEt.setHint("SNI Host (optional)");
        container.addView(sniEt);

        android.widget.EditText payloadEt = new android.widget.EditText(this);
        payloadEt.setHint("Custom Payload (optional)");
        payloadEt.setMinLines(2);
        container.addView(payloadEt);

        new AlertDialog.Builder(this)
                .setTitle("Add Proxy Profile")
                .setView(scrollView)
                .setPositiveButton("Save & Use", (d, w) -> {
                    String host = hostEt.getText().toString().trim();
                    int port = 0;
                    try {
                        port = Integer.parseInt(portEt.getText().toString().trim());
                    } catch (NumberFormatException ignored) {
                    }
                    com.mashvpn.riotech.proxy.ProxyType type = types[typeSpinner.getSelectedItemPosition()];
                    String profileName = nameEt.getText().toString().trim();
                    if (TextUtils.isEmpty(profileName)) {
                        profileName = type.getDisplayName() + " Proxy";
                    }
                    String sni = sniEt.getText().toString().trim();
                    String payload = payloadEt.getText().toString();
                    com.mashvpn.riotech.proxy.ProxyConfig cfg = new com.mashvpn.riotech.proxy.ProxyConfig(
                            java.util.UUID.randomUUID().toString(),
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
                        Toast.makeText(this, "Invalid proxy host or port", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    proxyManager.save(cfg);
                    proxyManager.setActiveProxyId(cfg.getId());
                    Toast.makeText(this, "Proxy profile saved: " + cfg.getEndpointSummary(), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSniConfigDialog() {
        com.mashvpn.riotech.proxy.SniConfig currentSni = com.mashvpn.riotech.proxy.SniConfig.load(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        android.widget.CheckBox enableCb = new android.widget.CheckBox(this);
        enableCb.setText("Enable Custom SNI (Server Name Indication)");
        enableCb.setChecked(currentSni.isEnabled());
        container.addView(enableCb);

        android.widget.EditText hostEt = new android.widget.EditText(this);
        hostEt.setHint("SNI Hostname (e.g. bug.host.com)");
        hostEt.setText(currentSni.getHostname());
        container.addView(hostEt);

        new AlertDialog.Builder(this)
                .setTitle("Custom SNI Settings")
                .setView(container)
                .setPositiveButton("Save", (d, w) -> {
                    boolean enabled = enableCb.isChecked();
                    String hostname = hostEt.getText().toString().trim();
                    com.mashvpn.riotech.proxy.SniConfig newConfig = new com.mashvpn.riotech.proxy.SniConfig(enabled, hostname);
                    if (enabled && !newConfig.isValid()) {
                        Toast.makeText(this, "Invalid SNI hostname format", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    com.mashvpn.riotech.proxy.SniConfig.save(this, newConfig);
                    Toast.makeText(this, enabled ? "SNI enabled: " + hostname : "SNI disabled", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void handlePickedFile(@Nullable Uri uri) {
        if (uri == null) return;
        try {
            String content = CustomConfigManager.readTextFromUri(this, uri);
            String defaultName = CustomConfigManager.resolveDisplayName(this, uri);
            showEditorDialog(null, defaultName, content);
        } catch (Exception e) {
            Toast.makeText(this, "Could not read file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshList() {
        List<CustomConfig> configs = configManager.getAll();
        Server active = pref.getServer();
        String activeId = (active != null && active.isCustom()) ? active.getCustomId() : "";
        adapter.setData(configs, activeId);
        emptyState.setVisibility(configs.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(configs.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showEditorDialog(@Nullable CustomConfig existing,
                                  @Nullable String prefillName,
                                  @Nullable String prefillContent) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_custom_config_editor, null);

        TextView tvTitle = dialogView.findViewById(R.id.tvDialogTitle);
        TextInputEditText etName = dialogView.findViewById(R.id.etProfileName);
        TextInputEditText etContent = dialogView.findViewById(R.id.etOvpnContent);
        TextInputEditText etUsername = dialogView.findViewById(R.id.etUsername);
        TextInputEditText etPassword = dialogView.findViewById(R.id.etPassword);
        TextInputEditText etSniHost = dialogView.findViewById(R.id.etSniHost);
        TextView tvAuthDetected = dialogView.findViewById(R.id.tvAuthDetected);
        TextView tvError = dialogView.findViewById(R.id.tvValidationError);
        TextView btnPasteClipboard = dialogView.findViewById(R.id.btnClipboardPaste);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelEditor);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveEditor);

        boolean isEditing = existing != null;
        tvTitle.setText(isEditing ? R.string.editor_title_edit : R.string.editor_title_add);

        if (isEditing) {
            etName.setText(existing.getName());
            etContent.setText(existing.getOvpnContent());
            etUsername.setText(existing.getUsername());
            etPassword.setText(existing.getPassword());
            etSniHost.setText(existing.getSniHost());
        } else {
            if (!TextUtils.isEmpty(prefillName)) etName.setText(prefillName);
            if (!TextUtils.isEmpty(prefillContent)) etContent.setText(prefillContent);
        }

        Runnable updateAuthBadge = () -> {
            String text = etContent.getText() == null ? "" : etContent.getText().toString();
            tvAuthDetected.setVisibility(CustomConfigManager.requiresAuth(text) ? View.VISIBLE : View.GONE);
        };
        updateAuthBadge.run();

        etContent.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tvError.setVisibility(View.GONE);
                updateAuthBadge.run();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnPasteClipboard.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                ClipData clip = clipboard.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                    etContent.setText(clip.getItemAt(0).getText().toString());
                    Toast.makeText(this, "Pasted from clipboard", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(true)
                .create();

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String name = etName.getText() == null ? "" : etName.getText().toString().trim();
            String ovpnText = etContent.getText() == null ? "" : etContent.getText().toString().trim();
            String username = etUsername.getText() == null ? "" : etUsername.getText().toString().trim();
            String password = etPassword.getText() == null ? "" : etPassword.getText().toString().trim();

            CustomConfigManager.ValidationResult validation =
                    CustomConfigManager.validateOvpnConfig(this, ovpnText);

            if (!validation.valid) {
                tvError.setText(validation.errorMessage);
                tvError.setVisibility(View.VISIBLE);
                return;
            }

            if (TextUtils.isEmpty(name)) {
                name = validation.endpointSummary;
            }

            CustomConfig config = isEditing ? existing : new CustomConfig();
            config.setName(name);
            config.setOvpnContent(ovpnText);
            config.setUsername(username);
            config.setPassword(password);
            config.setEndpoint(validation.endpointSummary);
            config.setRequiresAuth(validation.requiresAuth);
            String sniHost = etSniHost.getText() == null ? "" : etSniHost.getText().toString().trim();
            config.setSniHost(sniHost);

            configManager.save(config);

            // If editing currently active config, update saved active server too
            Server current = pref.getServer();
            if (current != null && current.isCustom() && config.getId().equals(current.getCustomId())) {
                pref.saveServer(config.toServer());
            }

            dialog.dismiss();
            refreshList();
            Toast.makeText(this, "Custom config saved", Toast.LENGTH_SHORT).show();

            if (!isEditing) {
                selectAndConnect(config);
            }
        });

        dialog.show();
    }

    private void selectAndConnect(CustomConfig config) {
        Server server = config.toServer();
        pref.saveServer(server);

        Intent result = new Intent();
        result.putExtra(MainActivity.EXTRA_SERVER, server);
        result.putExtra(MainActivity.EXTRA_CONNECT_NOW, true);
        setResult(Activity.RESULT_OK, result);
        finish();
    }

    @Override
    public void onSelect(CustomConfig config) {
        selectAndConnect(config);
    }

    @Override
    public void onEdit(CustomConfig config) {
        showEditorDialog(config, null, null);
    }

    @Override
    public void onDelete(CustomConfig config) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Config")
                .setMessage("Remove \"" + config.getName() + "\" from saved custom configs?")
                .setPositiveButton("Delete", (d, w) -> {
                    configManager.delete(config.getId());
                    Server active = pref.getServer();
                    if (active != null && active.isCustom() && config.getId().equals(active.getCustomId())) {
                        pref.saveServer(new Server());
                    }
                    refreshList();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}

