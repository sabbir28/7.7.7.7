package com.mashvpn.riotech.activity;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.adapter.V2RayConfigAdapter;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.Pref;
import com.mashvpn.riotech.utils.Utils;
import com.mashvpn.riotech.v2ray.V2RayConfig;
import com.mashvpn.riotech.v2ray.V2RayManager;

import java.util.List;

public class V2RayConfigActivity extends AppCompatActivity implements V2RayConfigAdapter.OnV2RayActionListener {

    private V2RayManager v2RayManager;
    private Pref pref;
    private V2RayConfigAdapter adapter;
    private RecyclerView recyclerView;
    private View emptyState;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_v2ray_config);

        Utils.setTools("V2Ray & VLESS Profiles", this);

        v2RayManager = new V2RayManager(this);
        pref = new Pref(this);

        recyclerView = findViewById(R.id.recyclerV2RayConfigs);
        emptyState = findViewById(R.id.emptyV2RayState);

        adapter = new V2RayConfigAdapter();
        adapter.setListener(this);
        recyclerView.setAdapter(adapter);

        MaterialButton btnImport = findViewById(R.id.btnImportV2Ray);
        MaterialButton btnPaste = findViewById(R.id.btnPasteV2Ray);

        btnImport.setOnClickListener(v -> showEditorDialog(null));
        btnPaste.setOnClickListener(v -> pasteFromClipboardAndOpen());

        refreshList();
    }

    private void pasteFromClipboardAndOpen() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && clipboard.hasPrimaryClip()) {
            ClipData clip = clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                String text = clip.getItemAt(0).getText().toString().trim();
                V2RayConfig cfg = V2RayConfig.parseUri(text);
                if (cfg != null && cfg.isValid()) {
                    v2RayManager.save(cfg);
                    refreshList();
                    Toast.makeText(this, "Imported from clipboard: " + cfg.getName(), Toast.LENGTH_SHORT).show();
                    selectAndConnect(cfg);
                    return;
                }
            }
        }
        showEditorDialog(null);
        Toast.makeText(this, "Clipboard did not contain a valid vless:// or vmess:// link", Toast.LENGTH_SHORT).show();
    }

    private void refreshList() {
        List<V2RayConfig> configs = v2RayManager.getAll();
        adapter.setData(configs, v2RayManager.getActiveId());
        emptyState.setVisibility(configs.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(configs.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showEditorDialog(@Nullable V2RayConfig existing) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_v2ray_editor, null);

        TextInputEditText etLink = dialogView.findViewById(R.id.etV2RayLink);
        TextView tvError = dialogView.findViewById(R.id.tvV2RayError);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelV2Ray);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveV2Ray);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(true)
                .create();

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String link = etLink.getText() == null ? "" : etLink.getText().toString().trim();
            V2RayConfig config = V2RayConfig.parseUri(link);
            if (config == null || !config.isValid()) {
                tvError.setText("Invalid vless:// or vmess:// link format.");
                tvError.setVisibility(View.VISIBLE);
                return;
            }

            v2RayManager.save(config);
            dialog.dismiss();
            refreshList();
            Toast.makeText(this, "V2Ray profile saved", Toast.LENGTH_SHORT).show();
            selectAndConnect(config);
        });

        dialog.show();
    }

    private void selectAndConnect(V2RayConfig config) {
        v2RayManager.setActiveId(config.getId());

        Server server = new Server(
                config.getName(),
                "",
                "v2ray_dummy_config",
                "",
                "",
                true,
                config.getId(),
                config.getEndpointSummary()
        );
        pref.saveServer(server);

        Intent result = new Intent();
        result.putExtra(MainActivity.EXTRA_SERVER, server);
        result.putExtra(MainActivity.EXTRA_CONNECT_NOW, true);
        setResult(Activity.RESULT_OK, result);
        finish();
    }

    @Override
    public void onConnect(V2RayConfig config) {
        selectAndConnect(config);
    }

    @Override
    public void onDelete(V2RayConfig config) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Profile")
                .setMessage("Remove \"" + config.getName() + "\" from saved V2Ray configs?")
                .setPositiveButton("Delete", (d, w) -> {
                    v2RayManager.delete(config.getId());
                    refreshList();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}
