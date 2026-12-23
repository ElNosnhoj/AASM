package com.mag.anyauto;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;

/** Worker-thread routing. One stream belongs to the controls or the app until up/cancel. */
final class DirectInput {
    interface Button { void tap(float x,float y); }
    private MotionEvent last;
    private boolean button;
    private float startX,startY;
    private long down;

    void forward(MotionEvent e, Rect content, float scale, boolean control,
                 Touch.Sink sink, Button onButton) {
        int action = e.getActionMasked();
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) {
            cancel(sink);
            startX = e.getX();
            startY = e.getY();
            button = control;
            if (!button && !content.contains((int)startX,(int)startY)) return;
            // The projection host and phone do not necessarily share an uptime epoch.
            down = now;
        } else if (!button && last == null) return;
        boolean done = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        if (button) {
            if (action == MotionEvent.ACTION_UP && control &&
                    Math.hypot(e.getX()-startX,e.getY()-startY) < 24)
                onButton.tap(startX,startY);
            if (done || action == MotionEvent.ACTION_POINTER_DOWN) button = false;
            return;
        }
        int count = e.getPointerCount();
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i=0;i<count;i++) {
            props[i]=new MotionEvent.PointerProperties();
            coords[i]=new MotionEvent.PointerCoords();
            e.getPointerProperties(i,props[i]);
            e.getPointerCoords(i,coords[i]);
            props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i].x=map(coords[i].x,content.left,content.width(),scale);
            coords[i].y=map(coords[i].y,content.top,content.height(),scale);
        }
        MotionEvent out=MotionEvent.obtain(down,now,e.getAction(),count,props,coords,
                e.getMetaState(),0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        if (last != null) last.recycle();
        last = done ? null : MotionEvent.obtainNoHistory(out);
        sink.inject(out);
    }

    private static float map(float p,int origin,int size,float scale) {
        return Math.max(0,Math.min((p-origin)*scale,Math.round(size*scale)-1));
    }

    void cancel(Touch.Sink sink) {
        button=false;
        if (last == null) return;
        MotionEvent event=last;
        last=null;
        event.setAction(MotionEvent.ACTION_CANCEL);
        sink.inject(event);
    }
}
