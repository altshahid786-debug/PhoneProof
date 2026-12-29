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

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentPcSyncBinding;
import com.phoneproof.app.web.PcSyncClient;

import java.util.List;

/**
 * Offline local-LAN bridge screen connecting PhoneProof Android <-> PhoneProof Windows Desktop.
 * Supports pushing active Room sessions to PC and pulling Windows iPhone/Android scans into Room.
 */
public class PcSyncFragment extends Fragment {
    private FragmentPcSyncBinding binding;
    private PhoneProofViewModel viewModel;
    private String activeInspectionId;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPcSyncBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        Bundle args = getArguments();
        activeInspectionId = (args != null && args.getString("inspectionId") != null)
                ? args.getString("inspectionId")
                : viewModel.getActiveInspectionIdValue();

        binding.btnTestPcConn.setOnClickListener(v -> testConnection());
        binding.btnPushActiveToPc.setOnClickListener(this::pushActiveSession);
        binding.btnPullListFromPc.setOnClickListener(this::browseRemoteSessions);
    }

    private String readUrl() {
        return binding.etPcBridgeUrl.getText() == null ? "" : binding.etPcBridgeUrl.getText().toString().trim();
    }

    private void setStatus(String msg) {
        if (binding != null) {
            binding.tvPcSyncStatus.setText(msg);
        }
    }

    private void setButtonsEnabled(boolean enabled) {
        if (binding == null) {
            return;
        }
        binding.btnTestPcConn.setEnabled(enabled);
        binding.btnPushActiveToPc.setEnabled(enabled);
        binding.btnPullListFromPc.setEnabled(enabled);
    }

    private void testConnection() {
        String url = readUrl();
        setButtonsEnabled(false);
        setStatus("Checking PC bridge...");
        new Thread(() -> {
            try {
                String status = PcSyncClient.checkStatus(url);
                runUi(() -> {
                    setButtonsEnabled(true);
                    setStatus(status);
                });
            } catch (Exception ex) {
                runUi(() -> {
                    setButtonsEnabled(true);
                    setStatus("Error: " + ex.getMessage());
                });
            }
        }, "pc-sync-status").start();
    }

    private void pushActiveSession(View anchor) {
        String sessionId = (activeInspectionId != null && !activeInspectionId.isEmpty())
                ? activeInspectionId
                : viewModel.getActiveInspectionIdValue();
        if (sessionId == null || sessionId.isEmpty()) {
            Snackbar.make(anchor, "Open or create an inspection session first.", Snackbar.LENGTH_LONG).show();
            return;
        }
        String url = readUrl();
        setButtonsEnabled(false);
        setStatus("Exporting active session & pushing to Windows PC...");
        viewModel.exportInspectionBundleJson(
                sessionId,
                json -> new Thread(() -> {
                    try {
                        PcSyncClient.pushBundle(url, json);
                        runUi(() -> {
                            setButtonsEnabled(true);
                            setStatus("Pushed session " + sessionId.substring(0, Math.min(8, sessionId.length())) + " to Windows PC!");
                        });
                    } catch (Exception ex) {
                        runUi(() -> {
                            setButtonsEnabled(true);
                            setStatus("Push failed: " + ex.getMessage());
                        });
                    }
                }, "pc-sync-push").start(),
                err -> runUi(() -> {
                    setButtonsEnabled(true);
                    setStatus("Export failed: " + err);
                })
        );
    }

    private void browseRemoteSessions(View anchor) {
        String url = readUrl();
        setButtonsEnabled(false);
        setStatus("Fetching session list from Windows PC...");
        new Thread(() -> {
            try {
                List<PcSyncClient.RemoteBundleSummary> items = PcSyncClient.listBundles(url);
                runUi(() -> {
                    setButtonsEnabled(true);
                    if (items.isEmpty()) {
                        setStatus("Windows PC bridge returned 0 saved sessions.");
                        return;
                    }
                    String[] labels = new String[items.size()];
                    for (int i = 0; i < items.size(); i++) {
                        labels[i] = items.get(i).displayText();
                    }
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Pull Session from Windows PC")
                            .setItems(labels, (d, idx) -> pullSingleSession(anchor, url, items.get(idx)))
                            .setNegativeButton("Cancel", null)
                            .show();
                });
            } catch (Exception ex) {
                runUi(() -> {
                    setButtonsEnabled(true);
                    setStatus("Fetch failed: " + ex.getMessage());
                });
            }
        }, "pc-sync-list").start();
    }

    private void pullSingleSession(View anchor, String url, PcSyncClient.RemoteBundleSummary item) {
        setButtonsEnabled(false);
        setStatus("Downloading " + item.deviceLabel + "...");
        new Thread(() -> {
            try {
                String json = PcSyncClient.fetchBundleJson(url, item.id);
                viewModel.importInspectionBundleV1(
                        json,
                        importedId -> runUi(() -> {
                            setButtonsEnabled(true);
                            viewModel.setActiveInspectionId(importedId);
                            setStatus("Imported " + item.deviceLabel + " into Android Room!");
                            Snackbar.make(anchor, "Imported session from Windows PC!", Snackbar.LENGTH_LONG)
                                    .setAction("Open", v -> {
                                        Bundle b = new Bundle();
                                        b.putString("inspectionId", importedId);
                                        Navigation.findNavController(anchor).navigate(R.id.inspectionDetailFragment, b);
                                    })
                                    .show();
                        }),
                        err -> runUi(() -> {
                            setButtonsEnabled(true);
                            setStatus("Import failed: " + err);
                        })
                );
            } catch (Exception ex) {
                runUi(() -> {
                    setButtonsEnabled(true);
                    setStatus("Download failed: " + ex.getMessage());
                });
            }
        }, "pc-sync-pull").start();
    }

    private void runUi(Runnable r) {
        if (!isAdded()) {
            return;
        }
        requireActivity().runOnUiThread(() -> {
            if (isAdded() && binding != null) {
                r.run();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
