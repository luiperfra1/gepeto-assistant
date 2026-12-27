package local.gepetoassistant;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.LibVosk;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Audio samples and recognition results exist only in process memory. */
final class OfflineCommands implements AutoCloseable {
    static final int RATE = 16000;
    // Both "ge peto" and "je peto" have the same Spanish pronunciation.
    // A single spelling avoids dividing the posterior confidence between homophones.
    private static final String WAKE_GRAMMAR = "hola ge peto";
    private static final String END_GRAMMAR = "ge peto cuelga";
    private static final String[] WAKE = {"hola ge peto", "hola je peto", "hola gepeto", "hola jepeto"};
    private static final String[] END = {"ge peto cuelga", "je peto cuelga", "gepeto cuelga", "jepeto cuelga"};
    private final Model model;

    OfflineCommands(Context context, VoiceDiagnostics diagnostics) throws IOException {
        LibVosk.vosk_set_log_level(-1);
        diagnostics.model("Preparando archivos locales");
        File directory = installModel(context);
        diagnostics.model("Cargando modelo de español");
        model = new Model(directory.getAbsolutePath());
        diagnostics.model("Listo (español, 16 kHz)");
    }

    Recognizer recognizer(boolean hangup) throws IOException {
        JSONArray grammar = new JSONArray();
        grammar.put(hangup ? END_GRAMMAR : WAKE_GRAMMAR);
        grammar.put(hangup ? "cuelga" : "hola");
        grammar.put("[unk]");
        Recognizer recognizer = new Recognizer(model, RATE, grammar.toString());
        recognizer.setWords(true);
        return recognizer;
    }

    static final class Evaluation {
        final String text;
        final boolean matched;
        final String detail;

        Evaluation(String text, boolean matched, String detail) {
            this.text = text;
            this.matched = matched;
            this.detail = detail;
        }
    }

    static String partialText(String result) {
        try {
            return new JSONObject(result).optString("partial");
        } catch (Exception ignored) {
            return "";
        }
    }

    static Evaluation evaluate(String result, boolean hangup) {
        try {
            JSONObject json = new JSONObject(result);
            String recognized = json.optString("text").trim();
            if (recognized.isEmpty()) return new Evaluation("", false, "Sin voz reconocida");
            if (!Arrays.asList(hangup ? END : WAKE).contains(recognized)) {
                return new Evaluation(recognized, false, "No coincide con la frase de activación");
            }
            JSONArray words = json.optJSONArray("result");
            if (words == null || words.length() != recognized.split("\\s+").length) {
                return new Evaluation(recognized, false, "Resultado sin confianza por palabra");
            }
            double confidence = 1;
            for (int i = 0; i < words.length(); i++) {
                confidence = Math.min(confidence, words.getJSONObject(i).optDouble("conf", 0));
            }
            String level = String.format(Locale.ROOT, "%.0f%%", confidence * 100);
            if (confidence < 0.75) {
                return new Evaluation(recognized, false, "Coincide, confianza insuficiente (" + level + ")");
            }
            return new Evaluation(recognized, true, (hangup ? "Cuelgue" : "Activación") + " detectada (" + level + ")");
        } catch (Exception ignored) {
            return new Evaluation("", false, "Resultado de Vosk no válido");
        }
    }

    private static synchronized File installModel(Context context) throws IOException {
        File parent = new File(context.getFilesDir(), "vosk-es-0.42");
        File marker = new File(parent, ".complete");
        File model = new File(parent, "vosk-model-small-es-0.42");
        if (marker.isFile()) return model;
        if (!parent.mkdirs() && !parent.isDirectory()) throw new IOException("model directory");
        String prefix = parent.getCanonicalPath() + File.separator;
        try (ZipInputStream zip = new ZipInputStream(context.getAssets().open("model.zip"))) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                File output = new File(parent, entry.getName());
                if (!output.getCanonicalPath().startsWith(prefix)) throw new IOException("model path");
                if (entry.isDirectory()) {
                    if (!output.mkdirs() && !output.isDirectory()) throw new IOException("model directory");
                } else {
                    File dir = output.getParentFile();
                    if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("model directory");
                    try (OutputStream stream = new FileOutputStream(output)) {
                        int size;
                        while ((size = zip.read(buffer)) != -1) stream.write(buffer, 0, size);
                    }
                }
                zip.closeEntry();
            }
        }
        if (!new File(model, "am/final.mdl").isFile() || !marker.createNewFile())
            throw new IOException("incomplete model");
        return model;
    }

    @Override public void close() { model.close(); }
}
