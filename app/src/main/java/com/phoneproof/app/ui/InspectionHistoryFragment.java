package com.phoneproof.app.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentInspectionHistoryBinding;
import com.phoneproof.app.ui.adapter.InspectionAdapter;
import com.phoneproof.core.model.InspectionStatus;

public class InspectionHistoryFragment extends Fragment {
    private FragmentInspectionHistoryBinding binding;
    private PhoneProofViewModel viewModel;
    private InspectionAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentInspectionHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        adapter = new InspectionAdapter(inspection -> {
            viewModel.setActiveInspectionId(inspection.id);
            Bundle args = new Bundle();
            args.putString("inspectionId", inspection.id);
            Navigation.findNavController(view).navigate(R.id.inspectionDetailFragment, args);
        });
        binding.rvHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvHistory.setAdapter(adapter);

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.updateHistorySearch(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.chipGroupStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty() || checkedIds.contains(R.id.chipAll)) {
                viewModel.updateHistoryFilter(null);
            } else if (checkedIds.contains(R.id.chipInProgress)) {
                viewModel.updateHistoryFilter(InspectionStatus.IN_PROGRESS);
            } else if (checkedIds.contains(R.id.chipCompleted)) {
                viewModel.updateHistoryFilter(InspectionStatus.COMPLETED);
            } else if (checkedIds.contains(R.id.chipPaused)) {
                viewModel.updateHistoryFilter(InspectionStatus.PAUSED_DISCONNECTED);
            }
        });

        viewModel.observeFilteredHistory().observe(getViewLifecycleOwner(), list -> {
            adapter.submitList(list);
            boolean empty = list == null || list.isEmpty();
            binding.tvHistoryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
