package com.example.sagetech;

// Android uses -1 for undefined deltas. Never infer distance from visible rows.
final class Motion {
    private String source;
    private long time;
    private int y, delta;
    int sample(String key,long ms,int position,int dy,int height) {
        boolean same=key.equals(source) && ms>=time && ms-time<1500;
        if(same && ms==time && position==y && dy==delta) return 0;
        long change=same && position>=0 && y>=0 ? (long)position-y : 0;
        source=key;
        time=ms;
        y=position;
        delta=dy;
        long movement=dy==-1 ? change : dy;
        if(Math.abs(movement)>height*3L || (dy==-1 && change==0)) return -1;
        return (int)Math.abs(movement);
    }
}
