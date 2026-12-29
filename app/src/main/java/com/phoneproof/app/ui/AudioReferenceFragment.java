package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentAudioReferenceBinding;
import com.phoneproof.app.ui.audio.ToneGeneratorPlayer;

public class AudioReferenceFragment extends Fragment {
    private FragmentAudioReferenceBinding binding;
    private final ToneGeneratorPlayer player = new ToneGeneratorPlayer();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAudioReferenceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnTone250.setOnClickListener(v -> play(250));
        binding.btnTone1000.setOnClickListener(v -> play(1000));
        binding.btnTone4000.setOnClickListener(v -> play(4000));
        binding.btnStopTone.setOnClickListener(v -> stopTone());
    }

    private void play(int hz) {
        ToneGeneratorPlayer.Channel ch = ToneGeneratorPlayer.Channel.BOTH;
        int id = binding.cgChannel.getCheckedChipId();
        if (id == R.id.chipLeft) {
            ch = ToneGeneratorPlayer.Channel.LEFT_ONLY;
        } else if (id == R.id.chipRight) {
            ch = ToneGeneratorPlayer.Channel.RIGHT_ONLY;
        }
        player.startTone(hz, ch);
        binding.tvToneState.setText("Status: Playing " + hz + " Hz (" + ch.name() + ") on controller");
    }

    private void stopTone() {
        player.stop();
        if (binding != null) {
            binding.tvToneState.setText("Status: Stopped");
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        stopTone();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        player.stop();
        binding = null;
    }
}
