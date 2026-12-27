package local.gepetoassistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.widget.*;

public class MainActivity extends Activity {
    private TextView status;
    private TextView voiceDiagnostic;
    private Button toggle;
    private final Handler handler = new Handler();
    private final Runnable refresh = new Runnable() {
        @Override public void run() { update(); handler.postDelayed(this, 1000); }
    };
    private boolean manual;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        TextView title = new TextView(this);
        title.setText("Gepeto Assistant");
        title.setTextSize(30);
        layout.addView(title);
        status = new TextView(this);
        status.setTextSize(18);
        status.setPadding(0,padding,0,padding);
        layout.addView(status);
        toggle = button(layout, "Activar escucha", () -> {
            if (WakeService.instance != null) stopService(new Intent(this, WakeService.class));
            else start(false);
            update();
        });
        button(layout, "Llamar a mi Dot", () -> start(true));
        TextView diagnosticTitle = new TextView(this);
        diagnosticTitle.setText("Diagnóstico de voz");
        diagnosticTitle.setTextSize(21);
        diagnosticTitle.setPadding(0,padding,0,padding / 2);
        layout.addView(diagnosticTitle);
        voiceDiagnostic = new TextView(this);
        voiceDiagnostic.setTextSize(15);
        voiceDiagnostic.setTextIsSelectable(true);
        layout.addView(voiceDiagnostic);
        Switch detailedLog = new Switch(this);
        detailedLog.setText("Diagnóstico detallado en Logcat (temporal)");
        detailedLog.setChecked(WakeService.diagnostics.verbose);
        detailedLog.setOnCheckedChangeListener((v, checked) -> WakeService.diagnostics.verbose = checked);
        layout.addView(detailedLog);
        button(layout, "Configurar Dot e icono", () -> startActivity(new Intent(this, SettingsActivity.class)));
        button(layout, "Permitir accesibilidad", () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Switch lock = new Switch(this);
        lock.setText("Apagar pantalla al terminar (puede bloquearla)");
        lock.setChecked(Preferences.lockAfterCall(this));
        lock.setOnCheckedChangeListener((v, checked) -> Preferences.get(this).edit().putBoolean("lockAfterCall", checked).apply());
        layout.addView(lock);
        Switch hangup = new Switch(this);
        hangup.setText("Cuelgue por voz experimental (si Android comparte el micrófono)");
        hangup.setChecked(Preferences.voiceHangup(this));
        hangup.setOnCheckedChangeListener((v, checked) -> Preferences.get(this).edit().putBoolean("voiceHangup", checked).apply());
        layout.addView(hangup);
        button(layout, "Ajustes de batería de Android", () -> startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        TextView help = new TextView(this);
        help.setText("Di «Hola, Gepeto» para llamar. En HyperOS, permite autoinicio, ejecución en segundo plano y batería sin restricciones. Una pantalla con bloqueo seguro requiere desbloqueo manual. El audio de detección se procesa localmente.");
        help.setPadding(0,padding,0,0);
        layout.addView(help);
        scroll.addView(layout);
        setContentView(scroll);
    }

    private Button button(LinearLayout layout, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        layout.addView(button);
        return button;
    }

    private void start(boolean call) {
        if (call && ZipService.instance == null) {
            Toast.makeText(this, "Activa la accesibilidad de Gepeto Assistant.", Toast.LENGTH_LONG).show();
            return;
        }
        if (getPackageManager().getLaunchIntentForPackage(ZipService.CHATGPT) == null) {
            Toast.makeText(this, "Instala e inicia sesión en ChatGPT.", Toast.LENGTH_LONG).show();
            return;
        }
        manual = call;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            return;
        }
        Intent intent = new Intent(this, WakeService.class).setAction(call ? WakeService.CALL : WakeService.START);
        try {
            startForegroundService(intent);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Android impidió iniciar la escucha. Abre Gepeto Assistant e inténtalo otra vez.", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Concede el permiso para continuar.", Toast.LENGTH_LONG).show();
            return;
        }
        start(manual);
    }

    private void update() {
        WakeService service = WakeService.instance;
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean configured = enabled != null && enabled.contains(getPackageName() + "/");
        status.setText((service == null ? "Escucha desactivada\n" + Preferences.get(this).getString("lastStatus","") : service.status) + "\nDot: " + DotSettings.name(this)
            + "\nAccesibilidad: " + (ZipService.instance != null ? "activa" : configured ? "habilitada, sin conexión" : "pendiente"));
        voiceDiagnostic.setText(WakeService.diagnostics.summary());
        toggle.setText(service == null ? "Activar escucha" : "Desactivar escucha");
    }

    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
}
