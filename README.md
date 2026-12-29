# Scrollana 2.2.0

[Download the Android test build](https://github.com/Ailurus98/SageTech/releases/tag/v2.2.0)

The liquid glass interface defaults to dark mode. Turn on **Settings → Light glass** for a plain white background. Glass rendering uses the Field Meter shader on Android 13 and newer with a drawable fallback on older devices. See [Field Meter license](FIELD-METER-LICENSE.txt).

A local Android scroll-distance meter for Android 9 and later. Choose apps, review the accessibility disclosure, then enable Scrollana in Android Accessibility settings. Scroll in a selected app and return to Today. Tap a weekday to inspect it. History covers today and the preceding 29 days.

The default target is 50 metres per local day. Settings lets you change it, calibrate against a physical ruler, disable reminders, or erase measurements. Non-interactive accessibility banners appear when crossing 50%, 75% and 100%. No separate draw-over-apps or Internet permission is requested.

## What counts

The meter sums absolute vertical content displacement, including momentum, reversals and programmatic movement. It uses Android pixel deltas first. When unavailable, it compares recent nonnegative positions within the same package, window and view class. It drops exact repeated samples, resets position continuity after 1.5 seconds, and rejects single jumps beyond three display heights. It ignores visible row counts. Skipped events are diagnostic counts, not estimates of lost distance.

The reported vertical DPI converts pixels to metres. A ruler corrects the scale for future readings. Apps can coalesce or omit events, recycle positions, or report several lists under the same class. These limitations can cause both undercounts and overcounts. This is not finger travel or a clinical measure.

Only daily totals, per-app distances, counts and preferences persist. Older days are pruned on the next recorded day. The original arbitrary pixel counter is not migrated.

## Power use

Scrollana processes reported deltas individually and groups save requests into three-second batches during continuous scrolling. It flushes pending data on app changes, screen off, pause, dashboard refresh and normal service shutdown. An abrupt process kill can lose the pending batch. Pausing tracking removes the scroll event subscription. No polling timer runs on the dashboard.

BatchTest replays synthetic events and compares totals, counts and threshold crossings to per-event calculations. Save request counts are not physical writes or battery measurements.

## Windows build

Set JAVA_HOME to JDK 21 and install Android SDK platform 35 and build-tools 36.0.0. Run .\build.ps1 -SdkRoot "$env:LOCALAPPDATA\Android\Sdk" for the unsigned APK. Use .\build-local.ps1 with an existing Android debug keystore for local testing. Release distribution requires the matching release key for an in-place update of com.example.sagetech.

Run the standalone measurement checks with JDK 21:

    javac -d build app/src/main/java/Motion.java app/src/main/java/ScrollBatch.java tests/MotionTest.java tests/BatchTest.java
    java -cp build com.example.sagetech.MotionTest
    java -cp build com.example.sagetech.BatchTest

The original SageTech team project is preserved in Git history.
