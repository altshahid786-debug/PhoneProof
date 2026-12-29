package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.DialogRecordTestBinding;
import com.phoneproof.app.databinding.FragmentDiagnosticCentreBinding;
import com.phoneproof.app.ui.adapter.DiagnosticItemAdapter;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;

public class DiagnosticCentreFragment extends Fragment {
    private FragmentDiagnosticCentreBinding binding;
    private PhoneProofViewModel viewModel;
    private DiagnosticItemAdapter adapter;
    @Nullable
    private String sessionId;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDiagnosticCentreBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        Bundle args = getArguments();
        sessionId = (args != null && args.containsKey("inspectionId"))
                ? args.getString("inspectionId")
                : viewModel.getActiveInspectionIdValue();

        adapter = new DiagnosticItemAdapter(this::openRecordDialog);
        binding.rvDiagnostics.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvDiagnostics.setAdapter(adapter);

        binding.btnCreateSessionFromDiag.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.newInspectionFragment));

        if (sessionId == null || sessionId.isEmpty()) {
            binding.tvActiveSessionBanner.setText("No active inspection session selected. Create a session to record test results.");
            binding.btnCreateSessionFromDiag.setVisibility(View.VISIBLE);
            binding.rvDiagnostics.setVisibility(View.GONE);
            return;
        }

        viewModel.setActiveInspectionId(sessionId);
        binding.tvActiveSessionBanner.setText("Recording into session: " + sessionId.substring(0, Math.min(8, sessionId.length())));
        binding.btnCreateSessionFromDiag.setVisibility(View.GONE);
        binding.rvDiagnostics.setVisibility(View.VISIBLE);

        viewModel.observeResultsForInspection(sessionId).observe(getViewLifecycleOwner(), adapter::submitList);
    }

    private void openRecordDialog(TestResultEntity item) {
        if (sessionId == null || sessionId.isEmpty()) {
            return;
        }
        DialogRecordTestBinding dBinding = DialogRecordTestBinding.inflate(getLayoutInflater());
        dBinding.tvDialogGuidance.setText(item.category.getDisplayName() + " • "
                + item.testMethod.getDisplayLabel()
                + (item.errorInfo.isEmpty() ? "" : "\nNote: " + item.errorInfo));
        dBinding.etObservedValue.setText(item.actualValue);
        dBinding.etTechnicianNotes.setText(item.technicianNotes);

        switch (item.status) {
            case PASS:
                dBinding.rbPass.setChecked(true);
                break;
            case WARNING:
                dBinding.rbWarning.setChecked(true);
                break;
            case FAIL:
                dBinding.rbFail.setChecked(true);
                break;
            case UNAVAILABLE:
                dBinding.rbUnavailable.setChecked(true);
                break;
            default:
                dBinding.rbNotTested.setChecked(true);
                break;
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.testName)
                .setView(dBinding.getRoot())
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    TestStatus selected = TestStatus.NOT_TESTED;
                    int checkedId = dBinding.rgStatus.getCheckedRadioButtonId();
                    if (checkedId == R.id.rbPass) {
                        selected = TestStatus.PASS;
                    } else if (checkedId == R.id.rbWarning) {
                        selected = TestStatus.WARNING;
                    } else if (checkedId == R.id.rbFail) {
                        selected = TestStatus.FAIL;
                    } else if (checkedId == R.id.rbUnavailable) {
                        selected = TestStatus.UNAVAILABLE;
                    }
                    String observed = dBinding.etObservedValue.getText() == null
                            ? "" : dBinding.etObservedValue.getText().toString();
                    String notes = dBinding.etTechnicianNotes.getText() == null
                            ? "" : dBinding.etTechnicianNotes.getText().toString();
                    TestMethod method = item.testMethod == TestMethod.AUTOMATED_ADB
                            ? TestMethod.GUIDED_MANUAL
                            : item.testMethod;
                    viewModel.recordTestResult(sessionId, item.testId, selected, method, observed, notes);
                })
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
