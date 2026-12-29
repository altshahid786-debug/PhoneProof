package com.phoneproof.app.ui.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Plays clean 16-bit PCM reference sine tones on the controller device speakers/earpiece.
 * Never claims direct access to the target phone's audio hardware.
 */
public final class ToneGeneratorPlayer {
    public enum Channel {
        BOTH,
        LEFT_ONLY,
        RIGHT_ONLY
    }

    private static final int SAMPLE_RATE = 44_100;
    private static final double AMPLITUDE = 0.25; // Safe moderate listening level

    private final AtomicBoolean playing = new AtomicBoolean(false);
    private Thread playbackThread;

    public synchronized void startTone(int frequencyHz, Channel channel) {
        stop();
        playing.set(true);
        playbackThread = new Thread(() -> runLoop(frequencyHz, channel), "phoneproof-ref-tone");
        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    public synchronized void stop() {
        playing.set(false);
        if (playbackThread != null) {
            playbackThread.interrupt();
            playbackThread = null;
        }
    }

    private void runLoop(int frequencyHz, Channel channel) {
        int minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
        );
        if (minBuf <= 0) {
            playing.set(false);
            return;
        }
        int frameCount = Math.max(2048, minBuf / 4);
        short[] buffer = new short[frameCount * 2]; // Stereo interleaved

        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(frameCount * 4)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();

            track.play();
            double phase = 0.0;
            double phaseInc = (2.0 * Math.PI * frequencyHz) / SAMPLE_RATE;

            while (playing.get() && !Thread.currentThread().isInterrupted()) {
                for (int i = 0; i < frameCount; i++) {
                    short sample = (short) (Math.sin(phase) * AMPLITUDE * Short.MAX_VALUE);
                    phase += phaseInc;
                    if (phase >= 2.0 * Math.PI) {
                        phase -= 2.0 * Math.PI;
                    }
                    short left = (channel == Channel.RIGHT_ONLY) ? 0 : sample;
                    short right = (channel == Channel.LEFT_ONLY) ? 0 : sample;
                    buffer[i * 2] = left;
                    buffer[i * 2 + 1] = right;
                }
                int written = track.write(buffer, 0, buffer.length);
                if (written < 0) {
                    break;
                }
            }
        } catch (RuntimeException ignored) {
            // Audio device unavailable or interrupted safely
        } finally {
            playing.set(false);
            if (track != null) {
                try {
                    track.stop();
                } catch (IllegalStateException ignored) {
                }
                track.release();
            }
        }
    }
}
