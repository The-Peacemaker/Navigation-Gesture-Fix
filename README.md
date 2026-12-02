# Navigation Gesture Fix for Third-Party Launchers on Some Android OEM Skins

A practical workaround for the well-known **blank/frozen home-screen frame** that appears when returning home with a **system gesture navigation swipe** while using a **third-party launcher** on certain Android OEM skins.

> This repository documents the issue, the root cause observed during investigation, and a reproducible workaround approach. It is intentionally focused on the **approach**, not on promoting any app or service.

---

## The Issue

Many users of third-party launchers on some OEM Android builds report the same painful behavior:

- You swipe up from the bottom (system home gesture) while inside any app.
- Instead of immediately showing the third-party launcher home screen, the screen shows a **blank wallpaper frame / frozen transition** for a noticeable moment.
- After that delay, the launcher finally appears.

This makes daily use feel broken, even though the third-party launcher itself is not slow.

### What makes it especially confusing

- The same launcher can feel instant when opened by other means.
- Tapping a home action that triggers `GLOBAL_ACTION_HOME` / a normal home intent can be clean, while the **system gesture swipe** causes the blank frame.
- Changing animation scales, recompiling apps, or tweaking launcher flags often does **not** remove the blank frame.

---

## Observed Root Cause

The delay is not caused by the third-party launcher drawing slowly. It is caused by the **OEM system gesture/navigation pipeline** used for the swipe-home transition.

In the affected behavior observed:

| Transition trigger | Result |
|---|---|
| System gesture swipe home (OEM gesture pipeline) | Blank wallpaper/intermediate frame appears, then home |
| Programmatic home action (`GLOBAL_ACTION_HOME` / Home key event) | Clean transition, no blank wallpaper frame |

This indicates the problem sits in the **system gesture transition path**, not in the third-party launcher’s normal rendering path.

On affected devices, this is commonly tied to the OEM’s gesture/recents/launcher integration and the system navigation mode implementation.

---

## The Workaround Approach

The goal is simple:

> **Keep gesture-style navigation for the user, but avoid the OEM gesture pipeline that produces the bad transition.**

### High-level strategy

1. **Move away from the OEM gesture navigation mode at the framework level**  
   Set the device to a navigation mode that does not use the problematic OEM gesture transition pipeline (commonly 3-button mode at framework level).

2. **Hide the visible 3-button bar**  
   Use system navigation bar overlays/settings so the user does not see 3 buttons. A gestural navigation bar overlay can preserve a gesture-like look.

3. **Provide gesture handling through an Accessibility Service**  
   Draw small edge/bottom `TYPE_ACCESSIBILITY_OVERLAY` touch regions and map gestures to accessibility global actions:
   - Bottom swipe up → `GLOBAL_ACTION_HOME`
   - Bottom swipe up + hold → `GLOBAL_ACTION_RECENTS`
   - Left/right edge swipe inward → `GLOBAL_ACTION_BACK`

4. **Make it feel like stock**  
   - Add a visible edge indicator during back swipe.
   - Commit back on release after a deliberate threshold (prevents accidental taps).
   - Exclude IME/keyboard inset area from edge overlays to avoid interfering with typing.
   - Keep bottom gesture behavior separate and stable.

### Why this works

The bad frame is tied to the OEM gesture transition. Accessibility global actions take the clean home/back/recents path. By handling gestures yourself and triggering global actions, you keep the gesture UX while bypassing the broken transition pipeline.

---

## Implementation Details

### Components

- **AccessibilityService**  
  - Handles touch overlays.
  - Detects gestures.
  - Performs `performGlobalAction(GLOBAL_ACTION_HOME/BACK/RECENTS)`.

- **Overlay windows** (`TYPE_ACCESSIBILITY_OVERLAY`)  
  - Bottom overlay: home/recents gesture.
  - Left/right edge overlays: back gesture.
  - Optional non-touchable indicator views for visual feedback.

- **Boot receiver / startup reapply**  
  - Reapplies required navigation settings on boot if the workaround was active.

### Required permissions/settings

- `BIND_ACCESSIBILITY_SERVICE` for the accessibility service.
- `WRITE_SECURE_SETTINGS` (granted through ADB/Shizuku/device owner flow depending on your setup) if the app applies navigation settings itself.
- Accessibility service must be enabled by the user.

### Navigation settings used in this workaround

> Exact behavior can vary by OEM/Android version. Test carefully and keep a rollback path.

```sh
# Framework mode that avoids OEM gesture pipeline on affected devices
adb shell settings put secure navigation_mode 0

# Hide navigation bar visuals / use immersive nav behavior (OEM dependent)
adb shell settings put global policy_control immersive.navigation=*

# Optional: hide nav bar indicator setting used by some OEMs
adb shell settings put secure hide_navigationbar_enable 1

# Replace visible 3-button bar with gestural overlay look (AOSP overlay names; OEMs may differ)
adb shell cmd overlay disable com.android.internal.systemui.navbar.threebutton
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
```

### Rollback

```sh
adb shell settings put secure navigation_mode 2
adb shell settings delete global policy_control
adb shell cmd overlay disable com.android.internal.systemui.navbar.gestural
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton
adb shell pm revoke <your.package.name> android.permission.WRITE_SECURE_SETTINGS
```

Then disable the accessibility service from system settings.

---

## Gesture Tuning Recommendations

- **Do not trigger back on touch down/move tap jitter.** Commit on release after a clear threshold.
- **Use a narrow edge capture zone** (e.g. ~16–20dp) to reduce accidental touches.
- **Exclude keyboard IME inset area** from edge overlays.
- **Show a visual indicator** so users know a back gesture is being recognized.
- **Keep bottom gestures simple**: short upward swipe = Home, upward swipe hold = Recents.

---

## Limitations

- This is a workaround, not an OEM firmware fix.
- OEM overlay names/settings may differ by device, Android version, and skin.
- `TYPE_ACCESSIBILITY_OVERLAY` can interact with edge content; tune width and thresholds carefully.
- Some OEMs may restrict overlay or navigation behavior.
- Test on your own device and keep rollback commands handy.

---

## Safety Notes

- Do **not** use root-only/system-modifying hacks unless you fully understand the risk.
- Keep a rollback path before changing navigation settings.
- Accessibility services are powerful; keep the implementation minimal and transparent.
- This project should only capture gestures needed for navigation, not read screen content.

---

## Build (reference)

This repo contains a minimal reference Android app (`app/`) demonstrating the approach.

You will need Android SDK build-tools/platform installed. Adjust paths for your environment. The included `build.ps1` is a simple reference script; review and adapt paths before use.

---

## Contributing

Issues and PRs are welcome, especially:
- OEM/device-specific setting differences
- Safer detection for navigation/IME insets
- Better gesture feel with minimal false positives
- Documentation improvements

Please avoid posting proprietary dumps or device-specific secrets.

---

## Disclaimer

This is an independent technical workaround shared for educational and interoperability purposes. Test at your own risk and keep rollback steps available.
