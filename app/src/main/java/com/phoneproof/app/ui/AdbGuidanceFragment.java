package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.phoneproof.app.databinding.FragmentAdbGuidanceBinding;
import com.phoneproof.app.ui.adapter.AllowlistAdapter;
import com.phoneproof.core.model.AdbCommandAllowlist;

public class AdbGuidanceFragment extends Fragment {
    private FragmentAdbGuidanceBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAdbGuidanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.rvAllowlist.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAllowlist.setAdapter(new AllowlistAdapter(AdbCommandAllowlist.getAllOperations()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
