package com.phoneproof.agent;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

import java.util.Locale;

/**
 * Native target-side speaker tone playback (AudioTrack) and live RAM-only microphone RMS/peak
 * meter (AudioRecord). Never saves or transmits audio data.
 */
final class AgentAudioHelper {
    private static final int SAMPLE_RATE = 44100;
    private AudioTrack track;
    private Thread playThread;
    private volatile boolean playing = false;

    interface MicCallback {
        void onResult(String summary, boolean ok);
    }

    void playTone(double freqHz, int channelMode) {
        stopTone();
        playing = true;
        playThread = new Thread(() -> {
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int bufSize = Math.max(minBuf, SAMPLE_RATE / 4);
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track = t;
            short[] pcm = new short[1024 * 2];
            double phase = 0;
            double inc = (2.0 * Math.PI * freqHz) / SAMPLE_RATE;
            double leftGain = channelMode == 2 ? 0.0 : 0.35;
            double rightGain = channelMode == 1 ? 0.0 : 0.35;
            try {
                t.play();
                while (playing) {
                    for (int i = 0; i < pcm.length; i += 2) {
                        double s = Math.sin(phase) * 32767.0;
                        phase += inc;
                        if (phase >= 2.0 * Math.PI) phase -= 2.0 * Math.PI;
                        pcm[i] = (short) (s * leftGain);
                        pcm[i + 1] = (short) (s * rightGain);
                    }
                    t.write(pcm, 0, pcm.length);
                }
            } catch (IllegalStateException ignored) {
                // Stopped concurrently
            } finally {
                try {
                    t.stop();
                } catch (IllegalStateException ignored) {
                }
                t.release();
            }
        }, "agent-audio-tone");
        playThread.start();
    }

    void stopTone() {
        playing = false;
        if (track != null) {
            try {
                track.pause();
                track.flush();
            } catch (IllegalStateException ignored) {
            }
        }
        track = null;
    }

    /**
     * Samples microphone input in RAM for ~2.5 seconds (zero file storage) and reports peak/RMS.
     * Caller must hold android.permission.RECORD_AUDIO.
     */
    @SuppressLint("MissingPermission")
    void sampleMicrophone(MicCallback callback) {
        new Thread(() -> {
            int minBuf = AudioRecord.getMinBufferSize(
                    16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) {
                callback.onResult("AudioRecord unavailable on this device.", false);
                return;
            }
            AudioRecord recorder = null;
            try {
                recorder = new AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        16000,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minBuf, 4096)
                );
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                    callback.onResult("Microphone could not initialize (in use by another app?).", false);
                    return;
                }
                short[] buf = new short[1024];
                recorder.startRecording();
                long endMs = System.currentTimeMillis() + 2500L;
                int maxPeak = 0;
                double sumSq = 0;
                long count = 0;
                while (System.currentTimeMillis() < endMs) {
                    int n = recorder.read(buf, 0, buf.length);
                    for (int i = 0; i < n; i++) {
                        int abs = Math.abs(buf[i]);
                        if (abs > maxPeak) maxPeak = abs;
                        sumSq += buf[i] * (double) buf[i];
                        count++;
                    }
                }
                if (count == 0) {
                    callback.onResult("No microphone samples captured.", false);
                    return;
                }
                double rms = Math.sqrt(sumSq / count);
                double peakPct = Math.min(100.0, (maxPeak / 32767.0) * 100.0);
                double rmsDb = rms > 1.0 ? 20.0 * Math.log10(rms / 32767.0) : -96.0;
                String msg = String.format(Locale.US,
                        "Peak %.0f%% • RMS %.1f dBFS (live mic verified, audio discarded)",
                        peakPct, rmsDb);
                callback.onResult(msg, maxPeak > 250);
            } catch (RuntimeException ex) {
                callback.onResult("Mic error: " + ex.getMessage(), false);
            } finally {
                if (recorder != null) {
                    try {
                        recorder.stop();
                    } catch (IllegalStateException ignored) {
                    }
                    recorder.release();
                }
            }
        }, "agent-mic-check").start();
    }
}
