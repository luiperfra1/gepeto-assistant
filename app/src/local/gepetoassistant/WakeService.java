package local.gepetoassistant;

import android.app.*;
import android.content.Intent;
import android.content.Context;
import android.media.*;
import android.os.*;
import android.util.Log;
import org.vosk.Recognizer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WakeService extends Service {
    static final String START = "local.gepetoassistant.START";
    static final String CALL = "local.gepetoassistant.CALL";
    private static final String STOP = "local.gepetoassistant.STOP";
    private static final String END = "local.gepetoassistant.END";
    static final String TAG = "GepetoAssistant";
    static volatile WakeService instance;
    static final VoiceDiagnostics diagnostics = new VoiceDiagnostics();

    private static final int NOTICE = 1;
    private static final String CHANNEL = "listening";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private PowerManager.WakeLock wakeLock;
    private OfflineCommands engine;
    private Capture capture;
    private Runnable afterCapture;
    private boolean continuous, destroyed, terminalError;
    private int errors;
    private enum Phase { IDLE, NAVIGATING, CALL, COOLDOWN }
    private Phase phase = Phase.IDLE;
    String status = "Preparando escucha…";

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        diagnostics.beginSession();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Escucha y llamadas", NotificationManager.IMPORTANCE_LOW));
        wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Gepeto:listen");
        wakeLock.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        String action = intent.getAction();
        if (STOP.equals(action)) { stopSelf(); return START_NOT_STICKY; }
        if (END.equals(action)) { requestHangup(); return START_NOT_STICKY; }
        try {
            startForeground(NOTICE, notification());
        } catch (RuntimeException error) {
            diagnostics.failure("Inicio de servicio de micrófono", error);
            stopSelf(); return START_NOT_STICKY;
        }
        if (CALL.equals(action) && ZipService.instance == null) {
            failStopped("Activa la accesibilidad antes de escuchar.");
            return START_NOT_STICKY;
        }
        if (START.equals(action)) {
            continuous = true;
            if (phase == Phase.IDLE && capture == null) startCapture(false);
        } else if (CALL.equals(action) && phase == Phase.IDLE) {
            beginCall();
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
            new Intent(this, LauncherActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Gepeto Assistant").setContentText(status).setContentIntent(open)
            .setStyle(new Notification.BigTextStyle().bigText(status)).setOnlyAlertOnce(true).setOngoing(true);
        if (phase == Phase.CALL) builder.addAction(new Notification.Action.Builder(null, "Colgar", command(END, 2)).build());
        builder.addAction(new Notification.Action.Builder(null, "Detener", command(STOP, 3)).build());
        return builder.build();
    }

    private PendingIntent command(String action, int id) {
        return PendingIntent.getService(this, id, new Intent(this, WakeService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    private void update(String value) {
        if (destroyed) return;
        status = value;
        Preferences.get(this).edit().putString("lastStatus", value).apply();
        Log.i(TAG, value);
        getSystemService(NotificationManager.class).notify(NOTICE, notification());
    }

    private void beginCall() {
        if (phase != Phase.IDLE || destroyed) return;
        phase = Phase.NAVIGATING;
        update("Abriendo ChatGPT…");
        stopCapture(() -> {
            ZipService accessibility = ZipService.instance;
            if (accessibility == null) navigationFailed(false, "Accesibilidad desactivada");
            else accessibility.launchCall();
        });
    }

    void callConfirmed() {
        if (phase != Phase.NAVIGATING || destroyed) return;
        phase = Phase.CALL;
        update("Llamada detectada. Escucha de activación en pausa.");
        if (Preferences.voiceHangup(this) && Build.VERSION.SDK_INT >= 29) {
            handler.postDelayed(() -> {
                if (phase != Phase.CALL || destroyed || capture != null) return;
                AudioManager audio = getSystemService(AudioManager.class);
                if (audio.getMode() == AudioManager.MODE_IN_COMMUNICATION || audio.getMode() == AudioManager.MODE_IN_CALL) {
                    startCapture(true);
                } else {
                    update("Colgar por voz no disponible. Usa el botón de ChatGPT.");
                }
            }, 2000);
        }
    }

    private void requestHangup() {
        if (phase != Phase.CALL || destroyed) return;
        stopCapture(() -> {
            if (ZipService.instance == null || !ZipService.instance.requestHangup()) {
                update("Abre ChatGPT y cuelga desde su pantalla.");
            } else update("Solicitud de cuelgue enviada…");
        });
    }

    void callFinished() {
        if (phase != Phase.CALL || destroyed) return;
        phase = Phase.COOLDOWN;
        update("Llamada finalizada.");
        stopCapture(() -> {
            if (Preferences.lockAfterCall(this) && ZipService.instance != null) {
                ZipService.instance.turnScreenOff();
            }
            recover();
        });
    }

    void navigationFailed(boolean possibleCall, String reason) {
        if (destroyed) return;
        if (possibleCall) {
            failStopped(reason + ". Comprueba la llamada en ChatGPT y activa de nuevo la escucha.");
            return;
        }
        phase = Phase.COOLDOWN;
        update(reason);
        stopCapture(this::recover);
    }

    private void recover() {
        if (!continuous) { stopSelf(); return; }
        handler.postDelayed(() -> {
            if (destroyed) return;
            phase = Phase.IDLE;
            startCapture(false);
        }, 3000);
    }

    void accessibilityDisconnected() {
        if (destroyed) return;
        if (continuous && (phase == Phase.IDLE || phase == Phase.COOLDOWN)) {
            diagnostics.error = "Accesibilidad desconectada; la detección local puede continuar.";
            update("Escucha local; accesibilidad pendiente para llamar.");
        } else {
            failStopped("Accesibilidad desconectada. Activa de nuevo la escucha.");
        }
    }

    void accessibilityConnected() {
        if (destroyed || !continuous || phase != Phase.IDLE) return;
        if (diagnostics.error.startsWith("Accesibilidad desconectada")) diagnostics.error = "";
        if (capture != null && diagnostics.microphone.startsWith("Grabando")) {
            update("Escuchando: Hola, Gepeto");
        }
    }

    private void failStopped(String message) {
        terminalError = true;
        if (diagnostics.error.isEmpty()) diagnostics.error = message;
        update(message);
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
        stopSelf();
    }

    private void startCapture(boolean hangup) {
        if (capture != null || destroyed) return;
        if (!hangup) {
            int mode = getSystemService(AudioManager.class).getMode();
            if (mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_IN_CALL) {
                failStopped("Hay una comunicación activa. Finalízala antes de escuchar.");
                return;
            }
        }
        Capture task = new Capture(hangup);
        capture = task;
        diagnostics.resetAudio();
        diagnostics.partial("");
        diagnostics.microphone("Inicializando");
        if (!wakeLock.isHeld()) wakeLock.acquire();
        update(hangup ? "Escuchando cuelgue (experimental)…" : "Preparando reconocimiento local…");
        worker.execute(task);
    }

    private void stopCapture(Runnable then) {
        if (capture == null) { then.run(); return; }
        capture.cancelled = true;
        afterCapture = then;
    }

    private final class Capture implements Runnable {
        final boolean hangup;
        volatile boolean cancelled;
        Capture(boolean hangup) { this.hangup = hangup; }

        @Override public void run() {
            boolean matched = false;
            boolean failed = false;
            AudioRecord record = null;
            String stage = "Modelo Vosk";
            try {
                if (engine == null) engine = new OfflineCommands(WakeService.this, diagnostics);
                else diagnostics.model("Listo (modelo reutilizado)");
                if (cancelled) return;
                stage = "Inicialización de AudioRecord";
                int minimum = AudioRecord.getMinBufferSize(OfflineCommands.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (minimum <= 0) throw new IllegalStateException("audio buffer");
                record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    OfflineCommands.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minimum, 6400));
                if (record.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("microphone unavailable");
                stage = "Gramática Vosk";
                try (Recognizer recognizer = engine.recognizer(hangup)) {
                    if (cancelled) return;
                    diagnostics.model("Listo (gramática activa)");
                    stage = "Inicio de captura";
                    record.startRecording();
                    if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("microphone unavailable");
                    diagnostics.error = "";
                    diagnostics.microphone("Grabando, 16 kHz");
                    handler.post(() -> {
                        if (capture == this && !cancelled && !destroyed)
                            update(hangup ? "Prueba de cuelgue activa: Gepeto, cuelga"
                                    : "Escuchando: Hola, Gepeto"
                                    + (ZipService.instance == null ? " (accesibilidad pendiente)" : ""));
                    });
                    short[] samples = new short[1600];
                    long mutedSince = 0;
                    long lastProbe = 0;
                    long lastPartial = 0;
                    while (!cancelled) {
                        stage = "Lectura del micrófono";
                        int count = record.read(samples, 0, samples.length);
                        if (cancelled) break;
                        if (count < 0) throw new IllegalStateException("AudioRecord.read devolvió " + count);
                        diagnostics.audio(samples, count);
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastProbe >= 1000) {
                            lastProbe = now;
                            if (Build.VERSION.SDK_INT >= 29) {
                                AudioRecordingConfiguration config = record.getActiveRecordingConfiguration();
                                boolean silenced = config != null && config.isClientSilenced();
                                if (silenced) {
                                    if (mutedSince == 0) mutedSince = now;
                                    diagnostics.microphone("Silenciado por Android");
                                    if (now - mutedSince >= 2000) throw new IllegalStateException("microphone silenced");
                                } else {
                                    mutedSince = 0;
                                    diagnostics.microphone(config == null ? "Grabando, estado de silencio desconocido"
                                            : "Grabando, no silenciado");
                                }
                            }
                            if (hangup) {
                                int mode = getSystemService(AudioManager.class).getMode();
                                if (mode != AudioManager.MODE_IN_COMMUNICATION && mode != AudioManager.MODE_IN_CALL)
                                    throw new IllegalStateException("communication mode changed");
                            }
                            diagnostics.heartbeat();
                        }
                        if (mutedSince != 0) continue;
                        if (count <= 0) continue;
                        stage = "Reconocimiento Vosk";
                        if (recognizer.acceptWaveForm(samples, count)) {
                            OfflineCommands.Evaluation result = OfflineCommands.evaluate(recognizer.getResult(), hangup);
                            diagnostics.finalPhrase(result);
                            if (result.matched) {
                                matched = true;
                                break;
                            }
                        } else if (now - lastPartial >= 250) {
                            lastPartial = now;
                            diagnostics.partial(OfflineCommands.partialText(recognizer.getPartialResult()));
                        }
                    }
                    java.util.Arrays.fill(samples, (short) 0);
                }
            } catch (Exception | LinkageError error) {
                failed = true;
                diagnostics.failure(stage, error);
                if (engine == null || "Gramática Vosk".equals(stage)) {
                    diagnostics.model("Error de inicialización");
                }
            } finally {
                if (record != null) {
                    try { record.stop(); } catch (RuntimeException ignored) { }
                    record.release();
                }
                diagnostics.microphone(failed ? "Liberado tras error" : "Liberado");
                final boolean result = matched, failure = failed;
                handler.post(() -> captureFinished(this, result, failure));
            }
        }
    }

    private void captureFinished(Capture task, boolean matched, boolean failed) {
        if (capture != task || destroyed) return;
        capture = null;
        if (wakeLock.isHeld()) wakeLock.release();
        Log.i(TAG, "Captura local liberada");
        if (afterCapture != null) {
            Runnable next = afterCapture;
            afterCapture = null;
            next.run();
            return;
        }
        if (task.cancelled) return;
        if (matched) {
            errors = 0;
            Log.i(TAG, task.hangup ? "Frase de cuelgue detectada" : "Frase de activación detectada");
            if (task.hangup) requestHangup();
            else beginCall();
        } else if (task.hangup) {
            update("Micrófono compartido no disponible. Cuelga en ChatGPT.");
        } else if (failed && ++errors <= 3) {
            update("Micrófono o modelo no disponible. Reintentando…");
            handler.postDelayed(() -> {
                if (!destroyed && phase == Phase.IDLE && capture == null) startCapture(false);
            }, errors * 5000L);
        } else {
            failStopped("Escucha detenida. Revisa los permisos y el micrófono.");
        }
    }

    @Override public void onDestroy() {
        destroyed = true;
        if (!terminalError) Preferences.get(this).edit().remove("lastStatus").apply();
        instance = null;
        handler.removeCallbacksAndMessages(null);
        if (capture != null) capture.cancelled = true;
        else diagnostics.microphone("Detenido");
        diagnostics.model("Liberando modelo");
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (ZipService.instance != null) ZipService.instance.cancel();
        worker.execute(() -> {
            if (engine != null) engine.close();
            if (instance == null) diagnostics.model("Sin cargar");
        });
        worker.shutdown();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }

}
