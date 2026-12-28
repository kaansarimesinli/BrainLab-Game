package components;

import javax.sound.sampled.*;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class AudioManager {

    private static final float CLICK_SAMPLE_RATE = 44100f;
    private static final double[] CLICK_PITCHES = {1.00, 1.05, 0.97, 1.02};
    private static volatile float masterVolume = 1f;
    private static volatile Clip[] clickPool;
    private static final AtomicBoolean clickLoading = new AtomicBoolean(false);
    private static final AtomicInteger clickIndex = new AtomicInteger(0);

    private volatile Thread player;
    private volatile FloatControl volumeControl;
    private volatile float volume = 1f;

    public void play(String path) {
        warmUpClickSound();
        URL url = Resources.url(path);
        if (url == null) {
            System.err.println("Audio resource not found: " + path);
            return;
        }
        Thread t = new Thread(() -> loop(url), "AudioManager");
        t.setDaemon(true);
        player = t;
        t.start();
    }

    private void loop(URL url) {
        Thread me = Thread.currentThread();
        AudioFormat format;

        try (AudioInputStream in = AudioSystem.getAudioInputStream(url)) {
            format = in.getFormat();
        } catch (Exception e) {
            e.printStackTrace();
            return;
        }

        int bufferSize = (int) (format.getFrameRate() * 0.15f) * format.getFrameSize();
        byte[] chunk = new byte[(int) (format.getFrameRate() * 0.02f) * format.getFrameSize()];

        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format, bufferSize);
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                volumeControl = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
                applyVolume();
            }
            line.start();

            while (player == me) {
                try (AudioInputStream in = AudioSystem.getAudioInputStream(url)) {
                    int n;
                    while (player == me && (n = in.read(chunk)) != -1) {
                        line.write(chunk, 0, n);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void setVolume(float value) {
        volume = Math.clamp(value, 0f, 1f);
        masterVolume = volume;
        applyVolume();
    }

    public static void playClick() {
        float vol = masterVolume;
        if (vol <= 0f) return;
        Clip[] pool = clickPool;
        if (pool == null) {
            warmUpClickSound();
            return;
        }
        int idx = Math.floorMod(clickIndex.getAndIncrement(), pool.length);
        Clip clip = pool[idx];
        if (clip == null) return;
        try {
            if (clip.isRunning()) {
                clip.stop();
            }
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                float dB = (float) (20 * Math.log10(vol));
                gain.setValue(Math.clamp(dB, gain.getMinimum(), gain.getMaximum()));
            }
            clip.setFramePosition(0);
            clip.start();
        } catch (Exception ignored) {
        }
    }

    private static void warmUpClickSound() {
        if (clickPool != null || !clickLoading.compareAndSet(false, true)) return;
        Thread loader = new Thread(() -> {
            AudioFormat format = new AudioFormat(CLICK_SAMPLE_RATE, 16, 1, true, false);
            Clip[] pool = new Clip[CLICK_PITCHES.length];
            for (int i = 0; i < CLICK_PITCHES.length; i++) {
                try {
                    byte[] pcm = buildPopSound(CLICK_PITCHES[i]);
                    Clip clip = AudioSystem.getClip();
                    clip.open(format, pcm, 0, pcm.length);
                    pool[i] = clip;
                } catch (Exception ignored) {
                    pool[i] = null;
                }
            }
            clickPool = pool;
        }, "ClickSoundLoader");
        loader.setDaemon(true);
        loader.start();
    }

    // SOFT BUBBLE / WOOD-TAP "PIT" SOUND MATCHING THE PUZZLE THEME
    private static byte[] buildPopSound(double pitchScale) {
        int samples = (int) (CLICK_SAMPLE_RATE * 0.052);
        byte[] data = new byte[samples * 2];
        double fStart = 520.0 * pitchScale;
        double fEnd = 760.0 * pitchScale;
        double phase = 0.0;

        for (int i = 0; i < samples; i++) {
            double t = i / (double) CLICK_SAMPLE_RATE;
            double p = Math.min(1.0, t / 0.022);
            double freq = fStart + (fEnd - fStart) * (1.0 - (1.0 - p) * (1.0 - p));
            phase += 2.0 * Math.PI * freq / CLICK_SAMPLE_RATE;

            double attack = (t < 0.0025) ? 0.5 * (1.0 - Math.cos(Math.PI * t / 0.0025)) : 1.0;
            double decay = Math.exp(-t / 0.013);
            double harmonicDecay = Math.exp(-t / 0.007);
            double tail = (i > samples - 120) ? (samples - i) / 120.0 : 1.0;

            double wave = Math.sin(phase) + 0.16 * harmonicDecay * Math.sin(2.0 * phase);
            double sample = wave * attack * decay * tail * 0.42;
            short s = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, (int) Math.round(sample * 32767.0)));
            data[i * 2] = (byte) (s & 0xFF);
            data[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    private void applyVolume() {
        FloatControl control = volumeControl;
        if (control == null) return;

        float dB = (volume <= 0f) ? control.getMinimum() : (float) (20 * Math.log10(volume));
        control.setValue(Math.clamp(dB, control.getMinimum(), control.getMaximum()));
    }
}