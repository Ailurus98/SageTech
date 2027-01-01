package com.example.sagetech;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.provider.Settings;
import java.time.*;
import java.time.format.*;
import java.util.*;

public class MainActivity extends Activity {
    int INK, DIM, MINT, BLUE;
    Glass backdrop;
    boolean light;
    SharedPreferences p;
    LinearLayout body,root;
    ScrollView scroll;
    int page,offset;
    LocalDate today;
    private final Runnable connectionUpdate=()->render();
    private final BroadcastReceiver dates=new BroadcastReceiver(){
        public void onReceive(Context context,Intent intent){
            if(!LocalDate.now().equals(today))render();
        }
    };
    boolean live;
    int dp(float x){return Math.round(getResources().getDisplayMetrics().density*x);}
    String date(){return today.minusDays(offset).toString();}
    float value(String day){return p.getFloat(day,0);}
    String metres(float n){return String.format(Locale.US,n<10?"%.2f m":"%.1f m",n);}
    int goal(){return p.getInt("goal",50);}
    public void onCreate(Bundle b){
        super.onCreate(b);
        p=getSharedPreferences("meter",0);
        root=column();
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets s=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                root.setPadding(s.left,s.top,s.right,s.bottom);
            }
            return i;
        });
        setContentView(root);
        if(b!=null){page=b.getInt("page");offset=b.getInt("offset");}
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("page",page);b.putInt("offset",offset);}
    protected void onResume(){
        super.onResume();
        IntentFilter filter=new IntentFilter(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(dates,filter);
        Tracker.connectionChanged=connectionUpdate;
        render();
    }
    protected void onPause(){
        unregisterReceiver(dates);
        if(Tracker.connectionChanged==connectionUpdate)Tracker.connectionChanged=null;
        super.onPause();
    }
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String s,float size,int color){
        TextView t=new TextView(this);
        t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(size>=16?"sans-serif-medium":"sans-serif",0));
        t.setPadding(0,dp(3),0,dp(3));
        if(size<=12)t.setLetterSpacing(.09f);
        return t;
    }
    Drawable glass(int radius){return backdrop.pane(radius,false);}
    void applyGlass(){
        light=p.getBoolean("light",false);
        INK=light?0xff101c30:0xfff5fbff;
        DIM=light?0xff30435b:0xffacbfcb;
        MINT=light?0xff005754:0xff97ffdf;
        BLUE=light?0xff284c97:0xffacccff;
        if(backdrop==null || !backdrop.matches(light,MINT)){
            backdrop=new Glass(root,light,MINT);
            root.setBackground(backdrop);
            if(Build.VERSION.SDK_INT>=30){
                int bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                getWindow().getInsetsController().setSystemBarsAppearance(light?bars:0,bars);
            }else{
                getWindow().getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
            }
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
        }
        backdrop.setQuiet(page!=0);
    }
    AlertDialog.Builder dialogBuilder(){
        return new AlertDialog.Builder(this,light?android.R.style.Theme_Material_Light_Dialog_Alert:android.R.style.Theme_Material_Dialog_Alert){
            @Override public AlertDialog show(){
                AlertDialog dialog=create();
                Window window=dialog.getWindow();
                window.setBackgroundDrawable(backdrop.dialog(28));
                // The pane is opaque. Window blur before show() also crashes on Android 16.
                dialog.show();
                for(int which:new int[]{-1,-2,-3})dialog.getButton(which).setTextColor(MINT);
                return dialog;
            }
        };
    }

    void stretch(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    TextView button(String s,boolean on,Runnable action){
        TextView t=label(s,14,on?(light?Color.WHITE:0xff092621):INK);
        t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(12),dp(8),dp(12),dp(8));
        t.setBackground(backdrop.pane(30,on));
        t.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
        return t;
    }
    void gap(LinearLayout l,int n){l.addView(new Space(this),dp(n),dp(n));}
    LinearLayout card(){
        LinearLayout l=column();l.setBackground(glass(28));
        l.setPadding(dp(19),dp(17),dp(19),dp(17));body.addView(l,-1,-2);gap(body,14);return l;
    }
    int displayedPage=-1;
    void go(int i){
        if(page==i){scroll.smoothScrollTo(0,0);return;}
        page=i;offset=0;render();
    }
    void render(){
        Tracker.flushPending();
        int previousY=displayedPage==page && scroll!=null?scroll.getScrollY():0;
        displayedPage=page;
        today=LocalDate.now();live=Tracker.connected;
        root.removeAllViews();
        applyGlass();
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);

        ScrollView current=scroll;
        if(previousY>0)current.post(()->current.scrollTo(0,previousY));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=column();body.setPadding(dp(18),dp(15),dp(18),dp(8));scroll.addView(body);
        LinearLayout head=row();body.addView(head);
        stretch(head,label(new String[]{"Scrollana","History","Settings"}[page],29,INK));
        boolean empty=Tracker.apps(p).isEmpty(),paused=p.getBoolean("paused",false);
        head.addView(label(empty?"SETUP":!live?"●  OFFLINE":paused?"Ⅱ  PAUSED":"●  LIVE",11,live&&!paused&&!empty?MINT:DIM));
        gap(body,14);
        if(page==2)settings();
        else if(page==1)history();
        else{
            LinearLayout dial=card();
            TextView cap=label("TODAY   /   VERTICAL TRAVEL",11,MINT);cap.setGravity(17);dial.addView(cap);
            dial.addView(new Dial(),-1,dp(240));
            LinearLayout stats=row();dial.addView(stats);
            metric(stats,metres(Math.max(0,goal()-value(date()))),"Remaining");
            metric(stats,String.valueOf(Tracker.apps(p).size()),"Apps");
            metric(stats,String.valueOf(p.getInt(date()+"+",0)),"Readings");
            gap(dial,14);
            dial.addView(button(empty?"Choose apps to track":!live?"Enable tracking":paused?"Resume tracking":"Pause tracking",empty||!live||paused,()->{
                if(empty)picker();else if(!live)consent();else toggle("paused",false);
            }),-1,-2);
            if(!empty){
                gap(dial,8);
                dial.addView(button("Manage apps",false,this::picker),-1,-2);
            }
            if(empty||!live)dial.addView(label(empty?"Pick the feeds you want to measure. Your data stays on this phone.":"Android accessibility access is needed to receive scroll distances.",13,DIM));
            week();breakdown();
        }
        LinearLayout nav=row();nav.setBackground(glass(34));nav.setPadding(dp(5),dp(5),dp(5),dp(5));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(dp(18),dp(6),dp(18),dp(12));root.addView(nav,lp);
        for(int i=0;i<3;i++){
            int j=i;
            TextView tab=button(new String[]{"Today","History","Settings"}[i],i==page,()->go(j));
            tab.setSelected(i==page);
            tab.setPadding(dp(3),dp(6),dp(3),dp(6));
            tab.setMaxLines(1);
            tab.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            stretch(nav,tab);
        }
    }
    void metric(LinearLayout r,String s,String title){
        LinearLayout l=column();l.setGravity(17);
        TextView number=label(s,17,INK), caption=label(title,13,DIM);
        for(TextView t:new TextView[]{number,caption}){
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setAutoSizeTextTypeUniformWithConfiguration(9,t==number?17:13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            l.addView(t,-1,dp(t==number?34:28));
        }
        stretch(r,l);
    }
    class Dial extends View{
        Dial(){super(MainActivity.this);setContentDescription(metres(value(date()))+" of "+goal()+" metres");}
        protected void onDraw(Canvas c){
            float cx=getWidth()/2f,cy=getHeight()*.54f,r=Math.min(cx-dp(16),cy-dp(20));
            Paint a=new Paint(3);a.setStrokeCap(Paint.Cap.ROUND);
            float f=value(date())/goal();
            a.setShader(new RadialGradient(cx,cy,r,new int[]{0x00132637,0x1519dad4,0x509cffef},new float[]{0,.82f,1},Shader.TileMode.CLAMP));
            c.drawCircle(cx,cy,r,a);a.setShader(null);
            a.setStyle(Paint.Style.STROKE);
            for(int i=0;i<=60;i++){
                c.save();c.rotate(-140+i*280/60f,cx,cy);
                a.setStrokeWidth(dp(1));a.setColor(i<=60*f?MINT:i%5==0?INK:(light?0x77314859:0x67cfe5ff));
                c.drawLine(cx,cy-r+dp(11),cx,cy-r+dp(i%5==0?20:15),a);c.restore();
            }
            RectF oval=new RectF(cx-r,cy-r,cx+r,cy+r);
            a.setColor(0x5549687c);a.setStrokeWidth(dp(10));c.drawArc(oval,130,280,false,a);
            a.setColor(0x75ffffff);a.setStrokeWidth(2);oval.inset(-dp(5),-dp(5));c.drawArc(oval,130,280,false,a);oval.inset(dp(5),dp(5));
            a.setStrokeWidth(dp(10));a.setShader(new LinearGradient(cx-r,0,cx+r,0,MINT,BLUE,Shader.TileMode.CLAMP));
            c.drawArc(oval,130,280*Math.min(1,f),false,a);a.setShader(null);
            a.setStyle(Paint.Style.FILL);a.setColor(MINT);
            double angle=Math.toRadians(130+280*Math.min(1,f));
            c.drawCircle(cx+r*(float)Math.cos(angle),cy+r*(float)Math.sin(angle),dp(6),a);
            a.setTextAlign(Paint.Align.CENTER);a.setTextSize(dp(13));
            c.drawText(Math.round(f*100)+"%  /  "+goal()+" m",cx,cy-dp(34),a);
            a.setColor(INK);a.setTextSize(dp(49));a.setTypeface(Typeface.create("sans-serif-light",0));
            String n=metres(value(date())).split(" ")[0];
            if(a.measureText(n)>r*1.46f)a.setTextSize(a.getTextSize()*r*1.46f/a.measureText(n));
            c.drawText(n,cx,cy+dp(16),a);
            a.setTextSize(dp(12));a.setLetterSpacing(.14f);c.drawText("METRES",cx,cy+dp(42),a);
        }
    }
    void week(){
        LinearLayout l=card(),r=row();l.addView(r);
        float sum=0,max=0.001f;
        for(int i=0;i<7;i++){float n=value(today.minusDays(i).toString());sum+=n;max=Math.max(n,max);}
        stretch(r,label("Last 7 days",18,INK));r.addView(label(metres(sum),16,MINT));
        gap(l,13);LinearLayout bars=row();l.addView(bars);
        for(int i=6;i>=0;i--){
            LocalDate day=today.minusDays(i);int index=i;
            float n=value(day.toString());
            LinearLayout cell=column();cell.setGravity(17);
            int h=(int)(54*n/max);
            gap(cell,54-h);View bar=new View(this);
            GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(8));g.setColors(new int[]{i==offset?MINT:BLUE,0x558db7ef});bar.setBackground(g);
            cell.addView(bar,dp(18),dp(4+h));
            cell.addView(label(day.format(DateTimeFormatter.ofPattern("EEE",Locale.ENGLISH)),12,i==offset?MINT:DIM));
            cell.setContentDescription(day+" "+metres(n));
            cell.setOnClickListener(v->{page=1;offset=index;render();});stretch(bars,cell);
        }
    }
    TextView dayButton(int step){
        TextView b=button(step>0?"‹":"›",false,()->{offset+=step;render();});
        b.setContentDescription(step>0?"Previous day":"Next day");
        b.setMinWidth(dp(48));
        b.setEnabled(offset+step>=0 && offset+step<30);
        if(!b.isEnabled())b.setAlpha(.35f);
        return b;
    }
    void history(){
        week();LinearLayout l=card(),r=row();l.addView(r);
        r.addView(dayButton(1));
        TextView t=label(today.minusDays(offset).format(DateTimeFormatter.ofPattern("EEE, d MMM")),17,INK);t.setGravity(17);stretch(r,t);
        r.addView(dayButton(-1));
        l.addView(label(metres(value(date())),32,MINT));
        l.addView(label(p.getInt(date()+"+",0)+" readings   ·   "+p.getInt(date()+"?",0)+" skipped events",14,DIM));
        breakdown();
    }
    void breakdown(){
        LinearLayout l=card();l.addView(label("By app",18,INK));
        List<String> keys=new ArrayList<>();
        String prefix=date()+"/";
        for(String k:p.getAll().keySet())if(k.startsWith(prefix))keys.add(k);
        keys.sort((a,b)->Float.compare(value(b),value(a)));
        if(keys.isEmpty())l.addView(label("Distances appear here after the first measured scroll.",14,DIM));
        for(String k:keys){
            String name=k.substring(11);
            try{name=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(name,0)).toString();}catch(Exception ignored){}
            gap(l,10);LinearLayout r=row();l.addView(r);stretch(r,label(name,15,INK));r.addView(label(metres(value(k)),15,MINT));
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
            bar.setProgress(Math.round(100*value(k)/value(date())));l.addView(bar,-1,dp(13));
        }
        body.addView(label("Estimated content travel in both directions, including momentum. Apps that omit scroll data may be undercounted.",13,DIM));
    }
    void toggle(String k,boolean fallback){p.edit().putBoolean(k,!p.getBoolean(k,fallback)).apply();render();}
    void settings(){
        LinearLayout l=card();
        option(l,"Light glass   ·   "+(light?"On":"Off"),()->toggle("light",false));
        gap(l,12);l.addView(label("Tracking",19,INK));
        option(l,"Manage apps   ·   "+Tracker.apps(p).size(),this::picker);
        option(l,live?"Manage accessibility access":"Enable tracking",this::consent);
        option(l,"Daily target   ·   "+goal()+" m",()->number(false));
        option(l,"Break reminders   ·   "+(p.getBoolean("nudges",true)?"On":"Off"),()->toggle("nudges",true));
        l.addView(label("Brief banners at 50%, 75% and 100% of your target. You can keep scrolling.",14,DIM));
        l=card();l.addView(label("Measurement",19,INK));
        option(l,p.contains("dpi")?"Recalibrate distance":"Calibrate distance",()->number(true));
        l.addView(label("Uses "+Math.round(p.getFloat("dpi",getResources().getDisplayMetrics().ydpi))+" pixels per vertical inch. Calibration affects future readings only. Automatic scrolling can also count.",14,DIM));
        l=card();l.addView(label("Privacy",19,INK));
        l.addView(label("Up to 30 days of daily app totals and event counts, stored locally. No screen content, account or network access.",14,DIM));
        option(l,"Erase history",()->dialogBuilder().setTitle("Erase all measurements?").setMessage("Your app choices and preferences will stay. This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Erase",(d,w)->{
            Tracker.beforeErase();
            SharedPreferences.Editor e=p.edit();for(String k:p.getAll().keySet())if(Character.isDigit(k.charAt(0)))e.remove(k);e.apply();render();
        }).show());
    }
    void option(LinearLayout l,String name,Runnable action){gap(l,10);l.addView(button(name,false,action),-1,-2);gap(l,5);}
    void consent(){
        dialogBuilder().setTitle("Allow scroll measurement?")
        .setMessage("Scrollana uses Android Accessibility to receive app identifiers and scroll positions from selected apps, even when Scrollana is closed. It saves daily totals on this device and can show break reminders. It cannot read screen contents. Disable the service in Android settings at any time.")
        .setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
    }
    void picker(){
        PackageManager pm=getPackageManager();
        Map<String,String> names=new HashMap<>();
        for(ResolveInfo i:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String pkg=i.activityInfo.packageName;
            if(!pkg.equals(getPackageName()))names.put(pkg,i.loadLabel(pm).toString());
        }
        Set<String> chosen=new HashSet<>(Tracker.apps(p));chosen.retainAll(names.keySet());
        List<String> ids=new ArrayList<>(names.keySet());ids.sort((a,b)->names.get(a).compareToIgnoreCase(names.get(b)));
        ids.sort(Comparator.comparing(id->!chosen.contains(id)));
        LinearLayout content=column();
        content.setPadding(dp(16),0,dp(16),0);
        EditText search=new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search apps");
        search.setHintTextColor(DIM);
        search.setTextColor(INK);
        content.addView(search,-1,-2);
        LinearLayout tabs=row();
        content.addView(tabs,-1,-2);
        int[] mode={0};
        TextView summary=label("",13,DIM);
        content.addView(summary);
        ListView list=new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        content.addView(list,-1,Math.min(dp(340),getResources().getDisplayMetrics().heightPixels/3));
        List<String> visible=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(new ContextThemeWrapper(this,
                light?android.R.style.Theme_Material_Light:android.R.style.Theme_Material),
                android.R.layout.simple_list_item_multiple_choice,visible){
            public View getView(int pos,View recycled,ViewGroup parent){
                TextView row=(TextView)super.getView(pos,recycled,parent);
                row.setText(names.get(getItem(pos)));
                row.setTextColor(INK);
                return row;
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->summary.setText(chosen.size()+" tracked   ·   "+(ids.size()-chosen.size())+" excluded"+(visible.isEmpty()?"   ·   No matches":""));
        Runnable filter=()->{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            list.clearChoices();
            visible.clear();
            for(String id:ids){
                if(mode[0]!=0 && (mode[0]==1)!=chosen.contains(id))continue;
                if(names.get(id).toLowerCase(Locale.ROOT).contains(q)||id.toLowerCase(Locale.ROOT).contains(q))visible.add(id);
            }
            adapter.notifyDataSetChanged();
            for(int i=0;i<visible.size();i++)if(chosen.contains(visible.get(i)))list.setItemChecked(i,true);
            list.setSelection(0);
            update.run();
        };
        TextView[] filters=new TextView[3];
        for(int i=0;i<3;i++){
            int index=i;
            TextView tab=label(new String[]{"All","Tracked","Excluded"}[i],14,INK);
            filters[i]=tab;
            tab.setMinHeight(dp(48));
            tab.setGravity(Gravity.CENTER);
            tab.setOnClickListener(v->{
                mode[0]=index;
                for(int j=0;j<filters.length;j++){
                    filters[j].setSelected(index==j);
                    filters[j].setTextColor(index==j?(light?Color.WHITE:0xff092621):INK);
                    GradientDrawable g=new GradientDrawable();
                    g.setColor(index==j?MINT:Color.TRANSPARENT);
                    g.setCornerRadius(dp(24));
                    filters[j].setBackground(g);
                }
                filter.run();
            });
            stretch(tabs,tab);
        }
        filters[0].performClick();
        list.setOnItemClickListener((parent,v,i,id)->{
            String pkg=visible.get(i);
            if(list.isItemChecked(i))chosen.add(pkg);else chosen.remove(pkg);
            if(mode[0]==0)update.run();
            else{
                int first=list.getFirstVisiblePosition();
                int top=list.getChildAt(0)==null?0:list.getChildAt(0).getTop();
                filter.run();
                list.setSelectionFromTop(first,top);
            }
        });
        LinearLayout bulk=row();
        content.addView(bulk,-1,-2);
        for(boolean add:new boolean[]{true,false}){
            TextView action=label(add?"Track shown":"Exclude shown",14,MINT);
            action.setGravity(Gravity.CENTER);
            action.setMinHeight(dp(48));
            action.setOnClickListener(v->{
                if(add)chosen.addAll(visible);else chosen.removeAll(visible);
                filter.run();
            });
            stretch(bulk,action);
        }
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){filter.run();}
        });
        dialogBuilder().setTitle("Track checked apps").setView(content)
        .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            p.edit().putStringSet("apps",chosen).apply();render();
            if(!chosen.isEmpty()&&!Tracker.connected)consent();
        }).show();
    }
    void number(boolean calibration){
        LinearLayout l=column();l.setPadding(dp(24),dp(8),dp(24),0);
        EditText input=new EditText(this);input.setTextColor(INK);input.setHintTextColor(DIM);input.setInputType(2);
        int length=dp(180);
        if(calibration){
            l.addView(label("Measure this vertical line with a ruler. Enter its length in millimetres (10–100).",15,DIM));
            gap(l,8);View line=new View(this);line.setBackgroundColor(MINT);l.setGravity(17);l.addView(line,dp(3),length);input.setHint("Millimetres");
        }else{input.setText(""+goal());input.selectAll();l.addView(label("Metres per day (1–10,000)",15,DIM));}
        l.addView(input,-1,-2);
        AlertDialog.Builder b=dialogBuilder().setTitle(calibration?"Calibrate":"Daily target").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null);
        if(calibration)b.setNeutralButton("Use device",(d,w)->{p.edit().remove("dpi").apply();render();});
        AlertDialog dialog=b.show();
        dialog.getButton(-1).setOnClickListener(v->{
            int n=0;try{n=Integer.parseInt(input.getText().toString());}catch(Exception ignored){}
            if(n<(calibration?10:1)||n>(calibration?100:10000)){input.setError("Outside allowed range");return;}
            if(calibration)p.edit().putFloat("dpi",length*25.4f/n).apply();else p.edit().putInt("goal",n).apply();
            dialog.dismiss();render();
        });
    }
}
