package com.mag.anyauto;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import java.util.ArrayList;

public final class DirectInputCheck {
    static final ArrayList<String> events = new ArrayList<>();
    static final DirectInput input = new DirectInput();
    static long start;
    static void observe(MotionEvent e) {
        if (e.getAction()==0) start=e.getDownTime();
        if (start!=e.getDownTime() || Math.abs(SystemClock.uptimeMillis()-e.getEventTime())>1000)
            throw new AssertionError("Bad gesture clock");
        events.add(e.getAction()+":"+Math.round(e.getX())+","+Math.round(e.getY()));
        e.recycle();
    }
    static void send(int a,int x,int y) {
        long t=SystemClock.uptimeMillis()+36000000L;
        MotionEvent e=MotionEvent.obtain(t,t,a,x,y,0);
        input.forward(e,new Rect(40,0,800,400),1.5f,x<40,DirectInputCheck::observe,
            (xx,yy)->events.add("button"));
        e.recycle();
    }
    public static void main(String[] args){
        for(int y:new int[]{80,350}){
            send(0,160,y);send(2,260,y);send(1,260,y);
        }
        send(0,15,60);send(1,15,60);
        send(0,80,200);send(2,15,200);input.cancel(DirectInputCheck::observe);
        send(1,15,200);
        String expected="[0:180,120, 2:330,120, 1:330,120, 0:180,525, 2:330,525, 1:330,525, button, 0:60,300, 2:0,300, 3:0,300]";
        if(!events.toString().equals(expected))throw new AssertionError(events);
        System.out.println("Direct input passed "+events);
    }
}
