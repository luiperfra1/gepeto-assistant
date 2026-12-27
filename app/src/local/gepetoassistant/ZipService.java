package local.gepetoassistant;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.util.Log;

/** Navigation adapted from Talk to Dot (MIT, looizao). */
public class ZipService extends AccessibilityService {
    static final String CHATGPT = "com.openai.chatgpt";
    static ZipService instance;
    private static final long WATCHDOG_MS = 120, RETRY_MS = 700, DOT_SETTLE_MS = 4000;
    private static final long CALL_LIMIT_MS = 30 * 60 * 1000;
    private static final String[] CALL = {"Call", "Call Dot", "Voice call", "Start call", "Start a call", "Start voice call", "Start a voice call", "Llamar", "Llamada de voz", "Iniciar llamada", "Iniciar llamada de voz"};
    private static final String[] END = {"End call", "Hang up", "End voice call", "End voice conversation", "Leave call", "Finalizar llamada", "Terminar llamada", "Colgar", "Salir de la llamada"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::step;
    private enum Phase { NONE, WAKING, NAVIGATING, CONNECTING, CALL }
    private Phase phase = Phase.NONE;
    private long deadline, startedAt, lastClick, composerSeenAt, endSeenAt;
    private int composerWindow = -1;
    private String lastAction = "", targetName;
    private boolean hangupRequested;

    @Override protected void onServiceConnected() {
        instance = this;
        if (WakeService.instance != null) WakeService.instance.accessibilityConnected();
    }
    @Override public void onDestroy() {
        cancel();
        instance = null;
        if (WakeService.instance != null) WakeService.instance.accessibilityDisconnected();
        super.onDestroy();
    }
    @Override public void onInterrupt() { }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (phase != Phase.NONE) schedule(0);
    }

    void launchCall() {
        if (phase != Phase.NONE) return;
        targetName = DotSettings.name(this);
        startedAt = SystemClock.elapsedRealtime();
        deadline = startedAt + 30000;
        lastClick = composerSeenAt = endSeenAt = 0;
        composerWindow = -1;
        lastAction = "";
        hangupRequested = false;
        phase = Phase.WAKING;
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard.isDeviceLocked() || (keyguard.isKeyguardLocked() && keyguard.isKeyguardSecure())) {
            fail(false, "Desbloquea la tablet para llamar");
            return;
        }
        try {
            if (!getSystemService(PowerManager.class).isInteractive() || keyguard.isKeyguardLocked()) {
                startActivity(new Intent(this, WakeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else openChatGpt();
        } catch (RuntimeException error) {
            fail(false, "Android impidió abrir ChatGPT");
        }
        if (phase != Phase.NONE) schedule(WATCHDOG_MS);
    }

    boolean waitingForWake() { return phase == Phase.WAKING; }

    void openChatGpt() {
        if (phase != Phase.WAKING) return;
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard.isDeviceLocked() || keyguard.isKeyguardLocked()) {
            fail(false, "Desbloquea la tablet para llamar"); return;
        }
        Intent launcher = getPackageManager().getLaunchIntentForPackage(CHATGPT);
        if (launcher == null) { fail(false, "ChatGPT no está instalado"); return; }
        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Intent dots = new Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/dots"))
                .setPackage(CHATGPT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        phase = Phase.NAVIGATING;
        deadline = SystemClock.elapsedRealtime() + 30000;
        try {
            if (dots.resolveActivity(getPackageManager()) != null) {
                try {
                    startActivity(dots);
                    Log.i(WakeService.TAG, "Enlace nativo Dots solicitado");
                } catch (RuntimeException error) {
                    startActivity(launcher);
                }
            } else {
                startActivity(launcher);
            }
            Log.i(WakeService.TAG, "Navegación a Dot iniciada");
            schedule(0);
        } catch (RuntimeException error) {
            fail(false, "Android impidió abrir ChatGPT");
        }
    }

    void wakeFailed() {
        if (phase == Phase.WAKING) fail(false, "Desbloquea la tablet o revisa los permisos de HyperOS");
    }

    void cancel() {
        phase = Phase.NONE;
        handler.removeCallbacks(tick);
    }

    private void fail(boolean possibleCall, String reason) {
        cancel();
        if (WakeService.instance != null) WakeService.instance.navigationFailed(possibleCall, reason);
    }

    private void schedule(long delay) {
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, delay);
    }

    private boolean isComposer(AccessibilityNodeInfo root) {
        return findAny(root, "Message " + targetName, "Mensaje a " + targetName,
            "Enviar mensaje a " + targetName, "Escribe a " + targetName, "Mensaje para " + targetName,
            "Envíale un mensaje a " + targetName) != null;
    }

    private AccessibilityNodeInfo findEndButton(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo end = findAny(root, END);
        if (end != null) return end;
        // "Finalizar" by itself is ambiguous outside the actual call screen.
        if (findAny(root, "Minimizar llamada") != null
                && findAny(root, "Cambiar salida de audio") != null) {
            return findAny(root, "Finalizar");
        }
        return null;
    }

    private AccessibilityNodeInfo chatRoot() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !CHATGPT.contentEquals(root.getPackageName()) || !root.refresh())
            return null;
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        return keyguard.isKeyguardLocked() ? null : root;
    }

    private void step() {
        if (phase == Phase.NONE) return;
        long now = SystemClock.elapsedRealtime();
        if (now >= deadline) {
            if (phase == Phase.CALL) {
                if (!hangupRequested && requestHangup()) schedule(500);
                else fail(true, "Tiempo máximo de llamada alcanzado");
            } else fail(phase == Phase.CONNECTING, phase == Phase.CONNECTING ? "No se pudo confirmar la llamada" : "No se encontró el Dot o el botón de llamada");
            return;
        }
        if (phase == Phase.WAKING) { schedule(500); return; }
        AccessibilityNodeInfo root = chatRoot();
        if (root != null) {
            boolean sidebar = findAny(root, "Scheduled", "Programado", "Programadas", "Tareas programadas", "Programados") != null
                    || (findAny(root, "Cerrar") != null && findAny(root, "Inicio") != null
                        && findAny(root, "Más") != null);
            boolean composer = !sidebar && isComposer(root);
            AccessibilityNodeInfo endButton = findEndButton(root);
            if (phase == Phase.CONNECTING) {
                if (endButton != null) {
                    phase = Phase.CALL;
                    deadline = now + CALL_LIMIT_MS;
                    endSeenAt = 0;
                    Log.i(WakeService.TAG, "Interfaz de llamada confirmada");
                    if (WakeService.instance != null) WakeService.instance.callConfirmed();
                }
            } else if (phase == Phase.CALL) {
                if (endButton == null && composer && !communicationMode()) {
                    if (endSeenAt == 0) endSeenAt = now;
                    if (now - endSeenAt >= 1200) { finishCall(); return; }
                } else endSeenAt = 0;
            } else if (phase == Phase.NAVIGATING) {
                if (endButton != null) {
                    fail(true, "Ya existe una llamada visible"); return;
                }
                if (composer) {
                    if (composerWindow != root.getWindowId() || composerSeenAt == 0) {
                        composerWindow = root.getWindowId(); composerSeenAt = now;
                    }
                    if (now - composerSeenAt >= 150) {
                        AccessibilityNodeInfo phone = findAny(root, CALL);
                        if (phone == null) phone = findAny(root, "Call " + targetName, "Call with " + targetName, "Llamar a " + targetName);
                        if (phone != null && click(phone, false)) {
                            phase = Phase.CONNECTING;
                            deadline = now + 15000;
                            Log.i(WakeService.TAG, "Botón de llamada solicitado");
                        }
                    }
                    schedule(WATCHDOG_MS); return;
                }
                composerSeenAt = 0; composerWindow = -1;
                if (!sidebar && "dot".equals(lastAction) && now - lastClick < DOT_SETTLE_MS) {
                    schedule(WATCHDOG_MS); return;
                }
                AccessibilityNodeInfo target;
                String action;
                if (sidebar) { target = findAny(root, targetName); action = "dot"; }
                else {
                    target = findAny(root, "Menu", "Menú", "Open menu", "Abrir menú", "Menú de navegación"); action = "menu";
                    if (target == null) {
                        action = "up";
                        target = findAny(root, "Navigate up", "Navegar para cima", "Navegar hacia arriba", "Volver");
                    }
                }
                if (target != null && (!action.equals(lastAction) || now-lastClick >= RETRY_MS)) {
                    if (click(target, true)) {
                        lastAction = action;
                        Log.i(WakeService.TAG, "Navegación: " + action);
                    }
                }
            }
        } else endSeenAt = 0;
        if (phase != Phase.NONE) schedule(phase == Phase.CALL ? 750 : WATCHDOG_MS);
    }

    private boolean communicationMode() {
        int mode = getSystemService(AudioManager.class).getMode();
        return mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_IN_CALL;
    }

    boolean requestHangup() {
        if (phase != Phase.CALL || hangupRequested) return false;
        AccessibilityNodeInfo root = chatRoot();
        if (root == null) return false;
        AccessibilityNodeInfo end = findEndButton(root);
        if (end == null || !click(end, false)) return false;
        hangupRequested = true;
        deadline = SystemClock.elapsedRealtime() + 15000;
        Log.i(WakeService.TAG, "Botón de cuelgue solicitado");
        return true;
    }

    private void finishCall() {
        cancel();
        Log.i(WakeService.TAG, "Fin de llamada confirmado");
        if (WakeService.instance != null) WakeService.instance.callFinished();
    }

    void turnScreenOff() {
        if (Build.VERSION.SDK_INT >= 28 && chatRoot() != null && !communicationMode()) {
            boolean requested = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            Log.i(WakeService.TAG, requested ? "Apagado de pantalla solicitado" : "Android rechazó el apagado");
        }
    }

    private AccessibilityNodeInfo findAny(AccessibilityNodeInfo node, String... wanted) {
        if (node == null) return null;
        if (node.isVisibleToUser()) {
            CharSequence[] labels = {node.getText(), node.getContentDescription(), node.getHintText()};
            for (CharSequence label : labels) {
                if (label != null) for (String value : wanted)
                    if (value.equals(label.toString())) return node;
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findAny(node.getChild(i), wanted);
            if (found != null) return found;
        }
        return null;
    }

    private boolean isCurrentChatGptWindow(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = chatRoot();
        return current != null && current.getWindowId() == node.getWindowId();
    }

    private boolean click(AccessibilityNodeInfo node, boolean allowGesture) {
        if (!isCurrentChatGptWindow(node) || !node.refresh() || !node.isVisibleToUser()) return false;
        AccessibilityNodeInfo parent = node;
        for (int i = 0; i < 6 && parent != null; i++, parent = parent.getParent()) {
            if (parent.isClickable() && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                lastClick = SystemClock.elapsedRealtime();
                return true;
            }
        }
        if (!allowGesture) return false;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (bounds.isEmpty() || !isCurrentChatGptWindow(node)) return false;
        Path path = new Path(); path.moveTo(bounds.centerX(), bounds.centerY());
        boolean dispatched = dispatchGesture(new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0, 80)).build(), null, null);
        if (dispatched) lastClick = SystemClock.elapsedRealtime();
        return dispatched;
    }
}
