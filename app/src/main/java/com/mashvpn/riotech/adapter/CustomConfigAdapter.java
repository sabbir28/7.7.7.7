package com.mashvpn.riotech.adapter;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.model.CustomConfig;

import java.util.ArrayList;
import java.util.List;

public class CustomConfigAdapter extends RecyclerView.Adapter<CustomConfigAdapter.ConfigViewHolder> {

    public interface OnConfigActionListener {
        void onSelect(CustomConfig config);
        void onEdit(CustomConfig config);
        void onDelete(CustomConfig config);
    }

    private final Context context;
    private final List<CustomConfig> items = new ArrayList<>();
    private String activeCustomId = "";
    private OnConfigActionListener listener;

    public CustomConfigAdapter(Context context) {
        this.context = context;
    }

    public void setListener(OnConfigActionListener listener) {
        this.listener = listener;
    }

    public void setData(List<CustomConfig> configs, String activeCustomId) {
        this.items.clear();
        if (configs != null) {
            this.items.addAll(configs);
        }
        this.activeCustomId = activeCustomId == null ? "" : activeCustomId;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ConfigViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_custom_config, parent, false);
        return new ConfigViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ConfigViewHolder holder, int position) {
        CustomConfig config = items.get(position);
        boolean isActive = !TextUtils.isEmpty(activeCustomId) && activeCustomId.equals(config.getId());

        holder.tvName.setText(TextUtils.isEmpty(config.getName()) ? "Custom VPN" : config.getName());
        holder.tvEndpoint.setText(TextUtils.isEmpty(config.getEndpoint()) ? "Custom OpenVPN" : config.getEndpoint());
        holder.tvActiveBadge.setVisibility(isActive ? View.VISIBLE : View.GONE);

        boolean hasCreds = !TextUtils.isEmpty(config.getUsername()) || config.isRequiresAuth();
        if (hasCreds) {
            holder.tvAuthTag.setVisibility(View.VISIBLE);
            holder.tvAuthTag.setText(!TextUtils.isEmpty(config.getUsername())
                    ? "Auth: " + config.getUsername()
                    : "Requires username / password");
        } else {
            holder.tvAuthTag.setVisibility(View.GONE);
        }

        int strokeColor = ContextCompat.getColor(context, isActive ? R.color.brand_orange : R.color.border_hairline);
        holder.card.setStrokeColor(strokeColor);
        holder.card.setStrokeWidth(isActive ? dpToPx(2) : dpToPx(1));

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onSelect(config);
        });
        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEdit(config);
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDelete(config);
        });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ConfigViewHolder extends RecyclerView.ViewHolder {
        MaterialCardView card;
        TextView tvName;
        TextView tvActiveBadge;
        TextView tvEndpoint;
        TextView tvAuthTag;
        ImageButton btnEdit;
        ImageButton btnDelete;

        ConfigViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardCustomConfig);
            tvName = itemView.findViewById(R.id.tvConfigName);
            tvActiveBadge = itemView.findViewById(R.id.tvActiveBadge);
            tvEndpoint = itemView.findViewById(R.id.tvConfigEndpoint);
            tvAuthTag = itemView.findViewById(R.id.tvAuthTag);
            btnEdit = itemView.findViewById(R.id.btnEditConfig);
            btnDelete = itemView.findViewById(R.id.btnDeleteConfig);
        }
    }
}

