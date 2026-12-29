package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.phoneproof.app.databinding.FragmentDisplayReferenceBinding;
import com.phoneproof.app.ui.view.ReferencePatternView;

/**
 * Displays solid RGB, Black/White/Grey, gradient, and alignment reference patterns
 * on the controller phone with explicit visual-reference-only disclosure.
 */
public class DisplayReferenceFragment extends Fragment {
    private FragmentDisplayReferenceBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDisplayReferenceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ReferencePatternView.Pattern initial = binding.patternView.getCurrentPattern();
        binding.tvPatternLabel.setText(initial.getLabel());

        View.OnClickListener cycle = v -> {
            ReferencePatternView.Pattern next = binding.patternView.nextPattern();
            binding.tvPatternLabel.setText(next.getLabel());
        };
        binding.patternView.setOnClickListener(cycle);
        binding.btnNextPattern.setOnClickListener(cycle);
        binding.btnClosePattern.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
