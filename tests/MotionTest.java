package com.example.sagetech;
public class MotionTest {
    static void check(int expected,int actual){
        if(expected!=actual)throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args){
        Motion m=new Motion();
        check(-1,m.sample("a",1,400,-1,1000));
        check(50,m.sample("a",2,450,-1,1000));
        check(100,m.sample("a",3,350,-1,1000));
        check(0,m.sample("a",3,350,-1,1000));
        check(42,m.sample("a",4,500,-42,1000));
        check(0,m.sample("a",5,500,0,1000));
        check(-1,m.sample("b",6,1,-1,1000));
        check(-1,m.sample("b",2000,800,-1,1000));
        check(-1,m.sample("b",2001,5000,-1,1000));
        check(-1,m.sample("b",2002,-1,Integer.MIN_VALUE,1000));
        check(120,m.sample("b",2003,-1,120,1000));
        check(-1,m.sample("c",2004,-1,-1,1000));
        System.out.println("12 checks passed");
    }
}
