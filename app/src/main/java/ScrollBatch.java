package com.example.sagetech;

// One batch belongs to one app and one local day. Keep the original order
// of float additions so reminder thresholds and stored values stay identical.
final class ScrollBatch {
    static final int INTERVAL_MS=3000;
    String day,pkg;
    float total,appTotal;
    int readings,skipped;
    boolean pending;
    boolean matches(String date,String name){
        return pending && date.equals(day) && name.equals(pkg);
    }
    void begin(String date,String name,float metres,float appMetres,int count,int missed){
        if(pending)throw new IllegalStateException("Flush before switching app or day");
        day=date; pkg=name; total=metres; appTotal=appMetres;
        readings=count; skipped=missed; pending=true;
    }
    void record(int pixels,float dpi){
        if(pixels<0){skipped++;return;}
        if(pixels==0)return;
        float distance=pixels/dpi*0.0254f;
        total+=distance;
        appTotal+=distance;
        readings++;
    }
    void clear(){pending=false;}
}
