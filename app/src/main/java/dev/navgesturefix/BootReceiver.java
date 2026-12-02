package dev.navgesturefix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String a = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a)) {
            try {
                String nav = Settings.Secure.getString(context.getContentResolver(), "navigation_mode");
                if ("0".equals(nav)) {
                    Settings.Global.putString(context.getContentResolver(), "policy_control", "immersive.navigation=*");
                    Settings.Secure.putString(context.getContentResolver(), "hide_navigationbar_enable", "1");
                }
                // Best-effort: overlay enable/disable normally persists across reboot, but try anyway.
                try {
                    Runtime.getRuntime().exec(new String[]{"sh", "-c",
                        "cmd overlay disable com.android.internal.systemui.navbar.threebutton; " +
                        "cmd overlay enable com.android.internal.systemui.navbar.gestural"});
                } catch (Exception ignored) {}
            } catch (Exception ignored) {}
        }
    }
}
