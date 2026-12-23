package com.mag.anyauto;

import android.app.Application;
import android.content.*;
import android.util.Log;
import java.io.*;
import java.util.Properties;

/** One launcher profile. Reapply only edited fields so device preferences survive updates. */
public final class LauncherConfig extends Application {
    private static final Properties profile = new Properties();
    public void onCreate() {
        super.onCreate();
        initialize(this);
    }
    static synchronized void initialize(Context context) {
        if (!profile.isEmpty()) return;
        try (InputStream in = context.getAssets().open("profile.properties")) {
            profile.load(in);
        } catch (IOException e) {
            Log.w("AAS", "No assigned launcher profile", e);
            return;
        }
        applyProfile(context, false);
    }

    static final String[] RUNTIME = {"full_screen","stretch_portrait","keep_phone_on",
            "keyboard_on_car","nav_bar","nav_right","pointer_buttons","virtual_height","disconnect_mode","phone_launch"};

    static void applyProfile(Context context, boolean reset) {
        SharedPreferences prefs = context.getSharedPreferences("anyauto", MODE_PRIVATE);
        SharedPreferences.Editor edit = prefs.edit();
        if (reset) edit.remove("force_surface").remove("aas_overlays").remove("trace_input").remove("sidebar_enabled").remove("button_location")
                .remove(Prefs.Timing.TAP.key).remove(Prefs.Timing.RELEASE.key);
        for (String key : RUNTIME) {
            if (!profile.containsKey(key)) continue;
            String value = profile.getProperty(key);
            if (!reset && value.equals(prefs.getString("profile." + key, null))) continue;
            edit.putString("profile." + key, value);
            if (key.equals("virtual_height") || key.equals("disconnect_mode") || key.equals("phone_launch")) edit.putInt(key, Integer.parseInt(value));
            else edit.putBoolean(key, Boolean.parseBoolean(value));
        }
        edit.apply();
    }
    static boolean direct() { return Boolean.parseBoolean(profile.getProperty("direct","false")); }
    public static String target() { return profile.getProperty("target", ""); }
    static Intent launchIntent(Context context) {
        String component=profile.getProperty("embedded_component");
        if (component != null)
            return Intent.makeMainActivity(new ComponentName(context.getPackageName(),component))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return context.getPackageManager().getLaunchIntentForPackage(target());
    }
    public static ComponentName resolve(Context context) {
        Intent launch = launchIntent(context);
        return launch == null ? null : launch.getComponent();
    }
}
