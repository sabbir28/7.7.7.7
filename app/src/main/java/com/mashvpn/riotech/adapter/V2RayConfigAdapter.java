package com.mashvpn.riotech.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.v2ray.V2RayConfig;

import java.util.ArrayList;
import java.util.List;

public class V2RayConfigAdapter extends RecyclerView.Adapter<V2RayConfigAdapter.ViewHolder> {

    public interface OnV2RayActionListener {
        void onConnect(V2RayConfig config);
        void onDelete(V2RayConfig config);
    }

    private List<V2RayConfig> items = new ArrayList<>();
    private String activeId = "";
    private OnV2RayActionListener listener;

    public void setListener(OnV2RayActionListener listener) {
        this.listener = listener;
    }

    public void setData(List<V2RayConfig> data, String activeId) {
        this.items = data == null ? new ArrayList<>() : data;
        this.activeId = activeId == null ? "" : activeId;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_v2ray_config, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        V2RayConfig config = items.get(position);
        holder.tvName.setText(config.getName());
        holder.tvEndpoint.setText(config.getEndpointSummary());
        holder.tvProtocol.setText(config.getProtocol().getDisplayName());

        boolean isActive = config.getId().equals(activeId);
        holder.btnConnect.setText(isActive ? "Active / Connected" : "Connect");

        holder.btnConnect.setOnClickListener(v -> {
            if (listener != null) listener.onConnect(config);
        });

        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDelete(config);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvEndpoint, tvProtocol;
        MaterialButton btnConnect, btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvConfigName);
            tvEndpoint = itemView.findViewById(R.id.tvConfigEndpoint);
            tvProtocol = itemView.findViewById(R.id.tvProtocolBadge);
            btnConnect = itemView.findViewById(R.id.btnConnect);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
