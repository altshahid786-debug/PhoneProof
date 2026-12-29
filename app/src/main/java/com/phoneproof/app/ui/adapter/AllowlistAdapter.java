package com.phoneproof.app.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.phoneproof.app.databinding.ItemAllowlistCommandBinding;
import com.phoneproof.core.model.AdbCommandAllowlist;

import java.util.List;

public class AllowlistAdapter extends RecyclerView.Adapter<AllowlistAdapter.ViewHolder> {
    private final List<AdbCommandAllowlist.Operation> items;

    public AllowlistAdapter(List<AdbCommandAllowlist.Operation> items) {
        this.items = items;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAllowlistCommandBinding binding = ItemAllowlistCommandBinding.inflate(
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
        private final ItemAllowlistCommandBinding binding;

        ViewHolder(ItemAllowlistCommandBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(AdbCommandAllowlist.Operation op) {
            binding.tvCommand.setText(op.getCommand());
            binding.tvCommandDesc.setText(op.getCategory().getDisplayName() + " — " + op.getDescription());
        }
    }
}
