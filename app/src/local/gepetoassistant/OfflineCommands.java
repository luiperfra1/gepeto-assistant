package local.gepetoassistant;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.LibVosk;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Audio samples and recognition results exist only in process memory. */
final class OfflineCommands implements AutoCloseable {
    static final int RATE = 16000;
    private static final String[] WAKE = {
        "hola gepeto", "hola gepetto", "hola je peto", "hola ge peto", "hola que peto"
    };
    private static final String[] END = {
        "gepeto cuelga", "gepetto cuelga", "je peto cuelga", "ge peto cuelga", "que peto cuelga"
    };
    private final Model model;

    OfflineCommands(Context context) throws IOException {
        LibVosk.vosk_set_log_level(-1);
        model = new Model(installModel(context).getAbsolutePath());
    }

    Recognizer recognizer(boolean hangup) throws IOException {
        JSONArray grammar = new JSONArray();
        for (String phrase : hangup ? END : WAKE) grammar.put(phrase);
        grammar.put("[unk]");
        Recognizer recognizer = new Recognizer(model, RATE, grammar.toString());
        recognizer.setWords(true);
        return recognizer;
    }

    static boolean matches(String result, boolean hangup) {
        try {
            JSONObject json = new JSONObject(result);
            if (!Arrays.asList(hangup ? END : WAKE).contains(json.optString("text"))) return false;
            JSONArray words = json.optJSONArray("result");
            if (words == null || words.length() < 2) return false;
            for (int i = 0; i < words.length(); i++) {
                if (words.getJSONObject(i).optDouble("conf", 0) < 0.75) return false;
            }
            return true;
        } catch (Exception ignored) {
            return false;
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
