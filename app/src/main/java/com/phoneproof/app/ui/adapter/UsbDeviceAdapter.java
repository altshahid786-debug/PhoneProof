package com.phoneproof.app.ui.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.phoneproof.app.R;
import com.phoneproof.app.databinding.ItemUsbDeviceBinding;
import com.phoneproof.core.usb.UsbDeviceReport;

import java.util.ArrayList;
import java.util.List;

public class UsbDeviceAdapter extends RecyclerView.Adapter<UsbDeviceAdapter.ViewHolder> {

    public interface OnDeviceClickListener {
        void onDeviceClick(UsbDeviceReport device);
    }

    private final List<UsbDeviceReport> items = new ArrayList<>();
    private final OnDeviceClickListener listener;

    public UsbDeviceAdapter(OnDeviceClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<UsbDeviceReport> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemUsbDeviceBinding binding = ItemUsbDeviceBinding.inflate(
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
        private final ItemUsbDeviceBinding binding;

        ViewHolder(ItemUsbDeviceBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(UsbDeviceReport item, OnDeviceClickListener listener) {
            Context ctx = binding.getRoot().getContext();
            binding.tvUsbTitle.setText(item.getDisplayTitle());
            binding.tvUsbIds.setText("VID:PID " + item.getFormattedVidPid()
                    + "  •  Interfaces: " + item.getDescriptor().getInterfaces().size()
                    + "  •  Perm: " + (item.getDescriptor().hasPermission() ? "Granted" : "Required"));
            binding.tvUsbSummary.setText(item.getClassification().getSummary());

            if (item.getClassification().isAdbReady()) {
                binding.tvUsbBadge.setText("ADB READY");
                binding.tvUsbBadge.setTextColor(ContextCompat.getColor(ctx, R.color.pp_status_pass));
                binding.tvUsbBadge.setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pp_status_pass_bg)));
            } else {
                binding.tvUsbBadge.setText("NO ADB");
                binding.tvUsbBadge.setTextColor(ContextCompat.getColor(ctx, R.color.pp_status_warning));
                binding.tvUsbBadge.setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pp_status_warning_bg)));
            }

            binding.getRoot().setOnClickListener(v -> listener.onDeviceClick(item));
        }
    }
}
