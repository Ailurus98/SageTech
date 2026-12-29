package com.example.sagetech;

import android.accessibilityservice.*;
import android.content.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import java.time.LocalDate;
import java.util.*;

public class Tracker extends AccessibilityService implements SharedPreferences.OnSharedPreferenceChangeListener {
    // Service, receiver and activity callbacks all run on the main thread.
    static boolean connected;
    static Runnable connectionChanged;
    private static Tracker active;
    private final ScrollBatch batch=new ScrollBatch();
    private final Runnable save=this::flush;
    private final Runnable dismiss=this::hide;
    private Set<String> selected=Collections.emptySet();
    private boolean nudges;
    private int goal;
    private float dpi;
    private long midnight;
    private String day;
    private String source,sourcePackage,sourceClass;
    private int sourceWindow;
    private final BroadcastReceiver changes=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            flush();
            midnight=0;
            motion=new Motion();
            hide();
        }
    };
    static void flushPending(){if(active!=null)active.flush();}
    private void flush(){
        if(!batch.pending)return;
        handler.removeCallbacks(save);
        String date=batch.day;
        SharedPreferences.Editor e=prefs.edit()
            .putFloat(date,batch.total).putInt(date+"+",batch.readings)
            .putInt(date+"?",batch.skipped);
        if(batch.appTotal>0)e.putFloat(date+"/"+batch.pkg,batch.appTotal);
        batch.clear();
        e.apply();
    }
    private void readOptions(){
        goal=prefs.getInt("goal",50);
        nudges=prefs.getBoolean("nudges",true);
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        dpi=prefs.getFloat("dpi",dm.ydpi>0?dm.ydpi:dm.densityDpi);
    }
    SharedPreferences prefs;
    Motion motion=new Motion();
    TextView banner;
    final android.os.Handler handler=new android.os.Handler();
    static Set<String> apps(SharedPreferences p){
        return p.getStringSet("apps",Collections.emptySet());
    }
    protected void onServiceConnected(){
        prefs=getSharedPreferences("meter",0);
        if(active!=this){
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(changes,filter);
            active=this;
        }
        prefs.registerOnSharedPreferenceChangeListener(this);
        readOptions();
        configure();
        connected=true;
        if(connectionChanged!=null)connectionChanged.run();
    }
    public void onSharedPreferenceChanged(SharedPreferences p,String k){
        if(k==null || k.equals("apps") || k.equals("paused")) configure();
        if(k==null || "nudges".equals(k) || "goal".equals(k) || "dpi".equals(k)){
            readOptions();
            if(!nudges)hide();
        }
    }
    void configure(){
        flush();
        hide();
        motion=new Motion();
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null)return;
        selected=prefs.getBoolean("paused",false)?Collections.emptySet():apps(prefs);
        info.eventTypes=selected.isEmpty()?0:AccessibilityEvent.TYPE_VIEW_SCROLLED;
        info.packageNames=selected.isEmpty()
            ? new String[]{getPackageName()} : selected.toArray(new String[0]);
        setServiceInfo(info);
    }
    public void onAccessibilityEvent(AccessibilityEvent event){
        if(prefs==null || event.getEventType()!=AccessibilityEvent.TYPE_VIEW_SCROLLED || selected.isEmpty()) return;
        String pkg=String.valueOf(event.getPackageName());
        if(!selected.contains(pkg))return;
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        int dy=event.getScrollDeltaY();
        if(dy==-1 && event.getScrollDeltaX()!=-1 && event.getScrollDeltaX()!=0)return;
        String type=String.valueOf(event.getClassName());
        if(!pkg.equals(sourcePackage) || sourceWindow!=event.getWindowId() || !type.equals(sourceClass)){
            sourcePackage=pkg; sourceClass=type; sourceWindow=event.getWindowId();
            source=pkg+":"+sourceWindow+":"+type;
        }
        int pixels=motion.sample(source,event.getEventTime(),event.getScrollY(),dy,dm.heightPixels);
        if(pixels==0)return;
        if(System.currentTimeMillis()>=midnight){
            flush();
            java.time.ZonedDateTime now=java.time.ZonedDateTime.now();
            LocalDate date=now.toLocalDate();
            day=date.toString();
            midnight=date.plusDays(1).atStartOfDay(now.getZone()).toInstant().toEpochMilli();
            if(!day.equals(prefs.getString("date",""))){
                SharedPreferences.Editor clean=prefs.edit().putString("date",day);
                String cutoff=date.minusDays(29).toString();
                for(String key:prefs.getAll().keySet())
                    if(key.length()>=10 && Character.isDigit(key.charAt(0)) && key.compareTo(cutoff)<0)clean.remove(key);
                clean.apply();
            }
        }
        if(!batch.matches(day,pkg)){
            flush();
            batch.begin(day,pkg,prefs.getFloat(day,0),prefs.getFloat(day+"/"+pkg,0),
                prefs.getInt(day+"+",0),prefs.getInt(day+"?",0));
            handler.postDelayed(save,ScrollBatch.INTERVAL_MS);
        }
        float old=batch.total;
        batch.record(pixels,dpi);
        float total=batch.total;
        if(nudges){
            if(old<goal && total>=goal)show("Daily target reached  ·  Take a breather",5000);
            else if(old<goal*.75 && total>=goal*.75)show("75% of your target  ·  Pause a moment",3500);
            else if(old<goal*.5 && total>=goal*.5)show("Halfway through your daily target",2200);
        }
    }
    void hide(){
        handler.removeCallbacks(dismiss);
        if(banner!=null)getSystemService(WindowManager.class).removeView(banner);
        banner=null;
    }
    void show(String message,int duration){
        hide();
        TextView v=new TextView(this);
        v.setText(message);
        v.setTextColor(0xffbaffed);
        v.setTextSize(15);
        float d=getResources().getDisplayMetrics().density;
        int pad=(int)(16*d);
        v.setPadding(pad,pad,pad,pad);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xf5122029);
        bg.setCornerRadius(pad*2);
        bg.setStroke(2,0x8096ffe1);
        v.setBackground(bg);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,2032,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        lp.y=pad*3;
        try{
            getSystemService(WindowManager.class).addView(v,lp);
            banner=v;
            handler.postDelayed(dismiss,duration);
        }catch(WindowManager.BadTokenException ignored){}
    }
    public void onInterrupt(){flush();hide();}
    public void onDestroy(){
        flush();
        if(active==this){
            unregisterReceiver(changes);
            active=null;
            connected=false;
            if(connectionChanged!=null)connectionChanged.run();
        }
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(this);
        hide();
        super.onDestroy();
    }
}
