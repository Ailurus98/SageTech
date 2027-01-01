package com.example.sagetech;

/** JNI boundary. All calls are serialized by the accessibility service main thread. */
final class Meter {
    static { System.loadLibrary("scrollana"); }
    private Meter() {}
    static native void reset();
    static native int sample(long time,int y,int dy,int dx,int height,int maxY);
    static native void begin(float total,float appTotal,int readings,int skipped);
    static native int record(int pixels,float dpi,int goal);
    static native float total();
    static native float appTotal();
    static native int readings();
    static native int skipped();
}
