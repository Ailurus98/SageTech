package com.example.sagetech;

import java.util.Arrays;

// Compare the previous per-event persistence model with a fixed three-second
// handler deadline. Times are simulated. This does not measure disk I/O or power.
public final class BatchTest {
    static void check(boolean condition){
        if(!condition)throw new AssertionError();
    }
    static void replay(int hz,int switchEvery){
        ScrollBatch b=new ScrollBatch();
        int writes=0,deadline=0,events=0,count=0,missed=0;
        float reference=0;
        float[] app=new float[2];
        String[] names={"reader","video"};
        for(int i=0;i<60*hz;i++){
            int ms=i*1000/hz;
            int index=(ms/switchEvery)%2;
            String pkg=names[index];
            if(b.pending && (ms>=deadline || !b.matches("today",pkg))){
                b.clear();
                writes++;
            }
            if(!b.pending){
                b.begin("today",pkg,reference,app[index],count,missed);
                deadline=ms+ScrollBatch.INTERVAL_MS;
            }
            int pixels=i%13==0?-1:32+i%400;
            float dpi=i<30*hz?420:411;
            float old=reference;
            if(pixels<0)missed++;
            else{
                float d=pixels/dpi*0.0254f;
                reference+=d;app[index]+=d;count++;
            }
            events++;
            float before=b.total;
            b.record(pixels,dpi);
            check(b.total==reference && b.appTotal==app[index]);
            check(b.skipped==missed && b.readings==count);
            for(float limit:new float[]{.5f,.75f,1})
                check((old<limit && reference>=limit)==(before<limit && b.total>=limit));
        }
        if(b.pending)writes++;
        check(writes==(switchEvery==2000?30:20));
        check(!b.matches("tomorrow",b.pkg));
        b.clear();
        check(!b.matches("today",b.pkg));
        System.out.println(hz+" Hz, "+Arrays.toString(app)+" metres: "+events+" -> "+writes+" save requests");
    }
    public static void main(String[] args){
        replay(5,60000);
        replay(20,60000);
        replay(60,60000);
        replay(20,2000);
        ScrollBatch b=new ScrollBatch();
        b.begin("d","p",2,1,3,4);
        b.record(-1,420);
        check(b.total==2 && b.appTotal==1 && b.readings==3 && b.skipped==5);
        b.clear();
        b.begin("next","p",0,0,0,0);
        check(b.total==0 && b.skipped==0 && b.readings==0);
    }
}
