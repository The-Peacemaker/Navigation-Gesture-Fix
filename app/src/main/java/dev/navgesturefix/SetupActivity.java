package dev.navgesturefix;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Color;
import android.view.ViewGroup;
import android.util.TypedValue;

public class SetupActivity extends Activity {
    private TextView status;
    private Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable refresh = new Runnable() { @Override public void run() { update(); handler.postDelayed(this, 1500); } };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(32), pad, dp(32));
        root.setBackgroundColor(Color.parseColor("#111111"));
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("GestureGuard");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Gesture navigation without the Oplus/Realme home-transition lag. No root. No buttons.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setTextColor(Color.parseColor("#BBBBBB"));
        sub.setPadding(0, dp(8), 0, dp(20));
        root.addView(sub);

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setTextColor(Color.parseColor("#DDDDDD"));
        status.setPadding(0, 0, 0, dp(20));
        root.addView(status);

        addButton(root, "1. Enable Accessibility Service", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (Exception e) { toast("Cannot open accessibility settings"); }
            }
        });

        addButton(root, "2. Apply Nav Fix (needs WRITE_SECURE_SETTINGS)", new View.OnClickListener() {
            @Override public void onClick(View v) { applyFix(); }
        });

        addButton(root, "3. Restore Stock Gesture Nav", new View.OnClickListener() {
            @Override public void onClick(View v) { restoreStock(); }
        });

        TextView help = new TextView(this);
        help.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        help.setTextColor(Color.parseColor("#999999"));
        help.setPadding(0, dp(24), 0, 0);
        help.setText(
            "If step 2 says permission denied, run this once via ADB or Shizuku:\n\n" +
            "adb shell pm grant dev.navgesturefix android.permission.WRITE_SECURE_SETTINGS\n\n" +
            "Then tap step 2 again. This keeps gesture navigation (swipe up = Home, swipe up and hold = Recents, swipe from edge = Back) but disables the stock Oplus gesture pipeline that causes the blank-home lag."
        );
        root.addView(help);

        setContentView(sv);
    }

    private void addButton(LinearLayout root, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        root.addView(b, lp);
    }

    private void applyFix() {
        boolean ok1 = putSecure("navigation_mode", "0");
        boolean ok2 = putGlobal("policy_control", "immersive.navigation=*");
        boolean ok3 = putSecure("hide_navigationbar_enable", "1");
        update();
        if (ok1 && ok2) toast("Nav fix applied. Enable the accessibility service for gestures.");
        else toast("Permission denied - grant WRITE_SECURE_SETTINGS via ADB/Shizuku.");
    }

    private void restoreStock() {
        boolean ok1 = putSecure("navigation_mode", "2");
        boolean ok2 = putGlobal("policy_control", null);
        putSecure("hide_navigationbar_enable", "3");
        update();
        if (ok1) toast("Stock gesture navigation restored.");
        else toast("Permission denied - grant WRITE_SECURE_SETTINGS via ADB/Shizuku.");
    }

    private boolean putSecure(String key, String value) {
        try { Settings.Secure.putString(getContentResolver(), key, value); return value == null ? Settings.Secure.getString(getContentResolver(), key) == null : value.equals(Settings.Secure.getString(getContentResolver(), key)); }
        catch (Exception e) { return false; }
    }
    private boolean putGlobal(String key, String value) {
        try { Settings.Global.putString(getContentResolver(), key, value); return value == null ? Settings.Global.getString(getContentResolver(), key) == null : value.equals(Settings.Global.getString(getContentResolver(), key)); }
        catch (Exception e) { return false; }
    }

    private void update() {
        String nav = Settings.Secure.getString(getContentResolver(), "navigation_mode");
        String pc = Settings.Global.getString(getContentResolver(), "policy_control");
        boolean acc = isAccessibilityEnabled();
        boolean writeSecure = canWriteSecure();
        StringBuilder sb = new StringBuilder();
        sb.append("Accessibility service: ").append(acc ? "ENABLED" : "NOT ENABLED").append("\n");
        sb.append("WRITE_SECURE_SETTINGS: ").append(writeSecure ? "GRANTED" : "NOT GRANTED").append("\n");
        sb.append("navigation_mode: ").append(nav).append(" (0=3btn/companion, 2=stock gestures)\n");
        sb.append("policy_control: ").append(pc).append("\n");
        sb.append("\nState: ");
        if (acc && "0".equals(nav)) sb.append("ACTIVE - gesture companion should be handling navigation.");
        else if ("2".equals(nav)) sb.append("STOCK - Oplus gesture pipeline active (lag may occur).");
        else sb.append("PARTIAL - check steps above.");
        status.setText(sb.toString());
    }

    private boolean isAccessibilityEnabled() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            ComponentName cn = new ComponentName(this, GestureService.class);
            return enabled.toLowerCase().contains(cn.flattenToString().toLowerCase());
        } catch (Exception e) { return false; }
    }

    private boolean canWriteSecure() {
        try {
            String old = Settings.Secure.getString(getContentResolver(), "navigation_mode");
            Settings.Secure.putString(getContentResolver(), "navigation_mode", old);
            return true;
        } catch (Exception e) { return false; }
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onResume() { super.onResume(); update(); handler.postDelayed(refresh, 1500); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
}
