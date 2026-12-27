package local.gepetoassistant;
import android.content.Context;
import android.content.SharedPreferences;

final class Preferences {
 static SharedPreferences get(Context c) { return c.getSharedPreferences("shortcut",0); }
 static boolean lockAfterCall(Context c) { return get(c).getBoolean("lockAfterCall",true); }
 static boolean voiceHangup(Context c) { return get(c).getBoolean("voiceHangup",false); }
}