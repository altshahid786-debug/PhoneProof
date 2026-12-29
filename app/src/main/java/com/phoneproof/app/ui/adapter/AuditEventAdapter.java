package com.phoneproof.app.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.phoneproof.app.databinding.ItemAuditEventBinding;
import com.phoneproof.app.ui.StatusStyleHelper;
import com.phoneproof.core.database.entity.AuditEventEntity;

import java.util.ArrayList;
import java.util.List;

public class AuditEventAdapter extends RecyclerView.Adapter<AuditEventAdapter.ViewHolder> {
    private final List<AuditEventEntity> items = new ArrayList<>();

    public void submitList(List<AuditEventEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAuditEventBinding binding = ItemAuditEventBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemAuditEventBinding binding;

        ViewHolder(ItemAuditEventBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(AuditEventEntity event) {
            binding.tvAuditType.setText(event.eventType);
            binding.tvAuditTime.setText(StatusStyleHelper.formatTimestamp(event.timestampMs));
            binding.tvAuditSummary.setText(event.summary);
        }
    }
}
