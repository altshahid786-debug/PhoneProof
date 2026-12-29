package com.phoneproof.app.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.phoneproof.app.databinding.ItemDiagnosticTestBinding;
import com.phoneproof.app.ui.StatusStyleHelper;
import com.phoneproof.core.database.entity.TestResultEntity;

import java.util.ArrayList;
import java.util.List;

public class DiagnosticItemAdapter extends RecyclerView.Adapter<DiagnosticItemAdapter.ViewHolder> {

    public interface OnTestClickListener {
        void onTestClick(TestResultEntity result);
    }

    private final List<TestResultEntity> items = new ArrayList<>();
    private final OnTestClickListener listener;

    public DiagnosticItemAdapter(OnTestClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<TestResultEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemDiagnosticTestBinding binding = ItemDiagnosticTestBinding.inflate(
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
        private final ItemDiagnosticTestBinding binding;

        ViewHolder(ItemDiagnosticTestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(TestResultEntity item, OnTestClickListener listener) {
            binding.tvTestName.setText(item.testName);
            StatusStyleHelper.applyTestStatus(binding.tvTestStatus, item.status);
            binding.tvTestMeta.setText(item.category.getDisplayName() + "  •  " + item.testMethod.getDisplayLabel());

            String detail;
            if (!item.actualValue.isEmpty()) {
                detail = "Observed: " + item.actualValue;
            } else if (!item.technicianNotes.isEmpty()) {
                detail = "Notes: " + item.technicianNotes;
            } else if (!item.errorInfo.isEmpty()) {
                detail = item.errorInfo;
            } else {
                detail = "Tap to record an honest observation for this check.";
            }
            binding.tvTestDetail.setText(detail);
            binding.getRoot().setOnClickListener(v -> listener.onTestClick(item));
        }
    }
}
