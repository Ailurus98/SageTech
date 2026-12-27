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
    static volatile boolean connected;
    SharedPreferences prefs;
    Motion motion=new Motion();
    TextView banner;
    final android.os.Handler handler=new android.os.Handler();
    static Set<String> apps(SharedPreferences p){
        return p.getStringSet("apps",Collections.emptySet());
    }
    protected void onServiceConnected(){
        prefs=getSharedPreferences("meter",0);
        prefs.registerOnSharedPreferenceChangeListener(this);
        configure();
        connected=true;
    }
    public void onSharedPreferenceChanged(SharedPreferences p,String k){
        if(k==null || k.equals("apps") || k.equals("paused")) configure();
        if(!p.getBoolean("nudges",true)) hide();
    }
    void configure(){
        hide();
        motion=new Motion();
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null)return;
        Set<String> selected=apps(prefs);
        info.packageNames=selected.isEmpty() || prefs.getBoolean("paused",false)
            ? new String[]{getPackageName()} : selected.toArray(new String[0]);
        setServiceInfo(info);
    }
    public void onAccessibilityEvent(AccessibilityEvent event){
        if(prefs==null || event.getEventType()!=AccessibilityEvent.TYPE_VIEW_SCROLLED || prefs.getBoolean("paused",false)) return;
        String pkg=String.valueOf(event.getPackageName());
        if(!apps(prefs).contains(pkg))return;
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        int dy=event.getScrollDeltaY();
        if(dy==-1 && event.getScrollDeltaX()!=-1 && event.getScrollDeltaX()!=0)return;
        int pixels=motion.sample(pkg+":"+event.getWindowId()+":"+event.getClassName(),event.getEventTime(),event.getScrollY(),dy,dm.heightPixels);
        if(pixels==0)return;
        String day=LocalDate.now().toString();
        if(!day.equals(prefs.getString("date",""))){
            SharedPreferences.Editor clean=prefs.edit().putString("date",day);
            String cutoff=LocalDate.now().minusDays(29).toString();
            for(String key:prefs.getAll().keySet())
                if(key.length()>=10 && Character.isDigit(key.charAt(0)) && key.compareTo(cutoff)<0)clean.remove(key);
            clean.apply();
        }
        if(pixels<0){
            prefs.edit().putInt(day+"?",prefs.getInt(day+"?",0)+1).apply();
            return;
        }
        float old=prefs.getFloat(day,0), distance=pixels/prefs.getFloat("dpi",dm.ydpi>0?dm.ydpi:dm.densityDpi)*0.0254f;
        float total=old+distance;
        prefs.edit().putFloat(day,total).putFloat(day+"/"+pkg,prefs.getFloat(day+"/"+pkg,0)+distance)
            .putInt(day+"+",prefs.getInt(day+"+",0)+1).apply();
        int goal=prefs.getInt("goal",50);
        if(prefs.getBoolean("nudges",true)){
            if(old<goal && total>=goal)show("Daily target reached  ·  Take a breather",5000);
            else if(old<goal*.75 && total>=goal*.75)show("75% of your target  ·  Pause a moment",3500);
            else if(old<goal*.5 && total>=goal*.5)show("Halfway through your daily target",2200);
        }
    }
    void hide(){
        handler.removeCallbacksAndMessages(null);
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
            handler.postDelayed(this::hide,duration);
        }catch(WindowManager.BadTokenException ignored){}
    }
    public void onInterrupt(){hide();}
    public void onDestroy(){
        connected=false;
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(this);
        hide();
        super.onDestroy();
    }
}
