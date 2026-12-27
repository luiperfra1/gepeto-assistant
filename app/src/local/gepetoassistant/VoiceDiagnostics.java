package local.gepetoassistant;

import android.os.SystemClock;
import android.util.Log;

/** Volatile, process-local diagnostics. Neither audio nor transcripts are persisted. */
final class VoiceDiagnostics {
    private static final String TAG = "GepetoVoice";
    volatile boolean verbose;
    volatile String microphone = "Detenido";
    volatile String model = "Sin cargar";
    volatile String partial = "";
    volatile String lastPhrase = "";
    volatile String detection = "Sin evaluar";
    volatile String error = "";
    private volatile long samples;
    private volatile long lastRead;
    private volatile int levelDb = -100;

    void beginSession() {
        partial = "";
        lastPhrase = "";
        detection = "Sin evaluar";
        error = "";
        microphone = "Detenido";
        model = "Sin cargar";
        resetAudio();
    }

    void resetAudio() {
        samples = 0;
        lastRead = 0;
        levelDb = -100;
    }

    void microphone(String value) {
        if (!value.equals(microphone)) Log.i(TAG, "Micrófono: " + value);
        microphone = value;
    }

    void model(String value) {
        if (!value.equals(model)) Log.i(TAG, "Modelo: " + value);
        model = value;
    }

    void audio(short[] buffer, int count) {
        if (count <= 0) return;
        long sum = 0;
        for (int i = 0; i < count; i++) {
            long value = buffer[i];
            sum += value * value;
        }
        double mean = (double) sum / count;
        levelDb = mean == 0 ? -100
                : Math.max(-100, (int) Math.round(10 * Math.log10(mean / (32768.0 * 32768.0))));
        samples += count;
        lastRead = SystemClock.elapsedRealtime();
    }

    void partial(String value) {
        if (!value.equals(partial) && verbose && !value.isEmpty()) {
            Log.i(TAG, "Parcial: " + value);
        }
        partial = value;
    }

    void finalPhrase(OfflineCommands.Evaluation result) {
        partial = "";
        if (result.text.isEmpty()) return;
        lastPhrase = result.text;
        detection = result.detail;
        if (verbose) Log.i(TAG, "Final: " + result.text + " | " + result.detail);
        else if (result.matched) Log.i(TAG, result.detail);
    }

    void heartbeat() {
        if (verbose) Log.i(TAG, "Audio: " + samples + " muestras, " + levelDb + " dBFS, " + microphone);
    }

    void failure(String stage, Throwable cause) {
        String message = cause.getMessage();
        error = stage + ": " + cause.getClass().getSimpleName()
                + (message == null || message.isEmpty() ? "" : " — " + message);
        Log.e(TAG, error);
        if (verbose) Log.e(TAG, "Detalle técnico", cause);
    }

    String summary() {
        String signal = "";
        if (samples > 0) {
            signal = " · " + samples + " muestras · " + levelDb + " dBFS";
            if (microphone.startsWith("Grabando") && SystemClock.elapsedRealtime() - lastRead > 2000) {
                signal += " · sin datos recientes";
            }
        }
        return "Micrófono: " + microphone + signal
                + "\nModelo Vosk: " + model
                + "\nParcial: " + display(partial)
                + "\nÚltima frase: " + display(lastPhrase)
                + "\nActivación: " + detection
                + "\nError: " + display(error);
    }

    private String display(String value) {
        return value.isEmpty() ? "—" : value;
    }
}
