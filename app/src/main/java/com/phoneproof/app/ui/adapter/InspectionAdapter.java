package com.phoneproof.app.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.phoneproof.app.databinding.ItemInspectionBinding;
import com.phoneproof.app.ui.StatusStyleHelper;
import com.phoneproof.core.database.entity.InspectionEntity;

import java.util.ArrayList;
import java.util.List;

public class InspectionAdapter extends RecyclerView.Adapter<InspectionAdapter.ViewHolder> {

    public interface OnInspectionClickListener {
        void onInspectionClick(InspectionEntity inspection);
    }

    private final List<InspectionEntity> items = new ArrayList<>();
    private final OnInspectionClickListener listener;

    public InspectionAdapter(OnInspectionClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<InspectionEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemInspectionBinding binding = ItemInspectionBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemInspectionBinding binding;

        ViewHolder(ItemInspectionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(InspectionEntity item, OnInspectionClickListener listener) {
            binding.tvDeviceLabel.setText(item.deviceLabel);
            StatusStyleHelper.applyInspectionStatus(binding.tvStatusBadge, item.status);
            String shortId = item.id.length() >= 8 ? item.id.substring(0, 8) : item.id;
            binding.tvSessionMeta.setText("Session " + shortId + "  •  "
                    + StatusStyleHelper.formatTimestamp(item.updatedAtMs)
                    + (item.consentGranted ? "  •  Consent Recorded" : "  •  No Consent"));
            binding.tvConnectionSummary.setText(item.connectionSummary);
            binding.getRoot().setOnClickListener(v -> listener.onInspectionClick(item));
        }
    }
}
