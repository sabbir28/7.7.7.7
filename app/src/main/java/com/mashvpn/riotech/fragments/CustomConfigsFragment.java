package com.mashvpn.riotech.fragments;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.activity.CustomConfigActivity;
import com.mashvpn.riotech.adapter.CustomConfigAdapter;
import com.mashvpn.riotech.model.CustomConfig;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.CustomConfigManager;
import com.mashvpn.riotech.utils.Pref;

import java.util.List;

public class CustomConfigsFragment extends Fragment implements CustomConfigAdapter.OnConfigActionListener {

    private RecyclerView recyclerView;
    private View emptyState;
    private CustomConfigAdapter adapter;
    private CustomConfigManager configManager;
    private Pref pref;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_custom_configs, container, false);

        configManager = new CustomConfigManager(requireContext());
        pref = new Pref(requireContext());

        recyclerView = view.findViewById(R.id.recycler_custom_tab);
        emptyState = view.findViewById(R.id.empty_custom_tab);
        MaterialButton btnManage = view.findViewById(R.id.btnManageCustomConfigs);

        adapter = new CustomConfigAdapter(requireContext());
        adapter.setListener(this);
        recyclerView.setAdapter(adapter);

        btnManage.setOnClickListener(v -> {
            if (getActivity() instanceof com.mashvpn.riotech.activity.ServersActivity) {
                ((com.mashvpn.riotech.activity.ServersActivity) getActivity()).openCustomConfigManager();
            } else if (getActivity() != null) {
                startActivity(new Intent(getActivity(), CustomConfigActivity.class));
            }
        });

        loadConfigs();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadConfigs();
    }

    private void loadConfigs() {
        if (configManager == null || adapter == null) return;
        List<CustomConfig> configs = configManager.getAll();
        Server active = pref.getServer();
        String activeId = (active != null && active.isCustom()) ? active.getCustomId() : "";
        adapter.setData(configs, activeId);
        emptyState.setVisibility(configs.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(configs.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onSelect(CustomConfig config) {
        if (getActivity() == null) return;
        Server server = config.toServer();
        pref.saveServer(server);

        Intent result = new Intent();
        result.putExtra(MainActivity.EXTRA_SERVER, server);
        result.putExtra(MainActivity.EXTRA_CONNECT_NOW, true);
        getActivity().setResult(Activity.RESULT_OK, result);
        getActivity().finish();
    }

    @Override
    public void onEdit(CustomConfig config) {
        if (getActivity() != null) {
            startActivity(new Intent(getActivity(), CustomConfigActivity.class));
            getActivity().finish();
        }
    }

    @Override
    public void onDelete(CustomConfig config) {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle("Delete Config")
                .setMessage("Remove \"" + config.getName() + "\"?")
                .setPositiveButton("Delete", (d, w) -> {
                    configManager.delete(config.getId());
                    Server active = pref.getServer();
                    if (active != null && active.isCustom() && config.getId().equals(active.getCustomId())) {
                        pref.saveServer(new Server());
                    }
                    loadConfigs();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}
