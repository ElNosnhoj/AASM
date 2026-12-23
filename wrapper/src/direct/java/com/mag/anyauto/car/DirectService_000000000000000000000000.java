package com.mag.anyauto.car;

import android.content.ComponentName;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.apps.auto.sdk.CarActivity;
import com.google.android.apps.auto.sdk.CarActivityService;
import com.mag.anyauto.LauncherConfig;
import com.mag.anyauto.Mirror;
import com.mag.anyauto.Shell;

/** Separate from the template service. Only packaged by the direct build variant. */
public final class DirectService_000000000000000000000000 extends CarActivityService {
    @Override public Class<? extends CarActivity> getCarActivity() { return Host.class; }

    public static final class Host extends CarActivity implements SurfaceHolder.Callback, Mirror.Nav {
        private com.google.android.gms.car.CarActivityHost host;
        @Override public void attach(com.google.android.gms.car.CarActivityHost host) {
            super.attach(host);
            this.host = host;
        }
        private Mirror mirror;
        private SurfaceView view;
        private AnySession.Disconnect disconnect;
        private boolean attached;

        @Override public void onCreate(Bundle state) {
            super.onCreate(state);
            ComponentName target = LauncherConfig.resolve(getApplicationContext());
            if (target == null) {
                TextView error = new TextView(this);
                error.setGravity(Gravity.CENTER);
                error.setTextColor(Color.WHITE);
                error.setText("Install or enable " + LauncherConfig.target() + " on your phone.");
                setContentView(error);
                return;
            }
            Shell.init(this);
            mirror = new Mirror(this, () -> {}, true, true);
            mirror.setNav(this);
            disconnect = new AnySession.Disconnect(getApplicationContext(), mirror);
            mirror.open(target);
            view = new SurfaceView(this);
            view.getHolder().addCallback(this);
            view.setOnTouchListener((v,event) -> {
                if (attached && mirror != null) mirror.raw(event);
                return true;
            });
            setContentView(view);
        }

        @Override public void surfaceCreated(SurfaceHolder holder) {}
        @Override public void surfaceChanged(SurfaceHolder holder,int format,int w,int h) {
            if (mirror == null || w <= 0 || h <= 0 || !holder.getSurface().isValid()) return;
            attached = true;
            Log.i("AAS.Direct","Surface "+w+"x"+h);
            mirror.surface(holder.getSurface(),w,h,Math.max(160,h*160/480));
        }
        @Override public void surfaceDestroyed(SurfaceHolder holder) {
            if (!attached) return;
            attached = false;
            mirror.surfaceGone();
        }
        @Override public void onBackPressed() {
            if (mirror != null && attached) mirror.back();
            else super.onBackPressed();
        }
        @Override public void closed() { if (host != null) host.finish(); }
        @Override public void message(String text,boolean longer) {
            Toast.makeText(getApplicationContext(),text,longer ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        }
        @Override public void onDestroy() {
            if (view != null) {
                view.setOnTouchListener(null);
                view.getHolder().removeCallback(this);
                surfaceDestroyed(view.getHolder());
                mirror.setNav(null);
                disconnect.end();
                mirror = null;
            }
            host = null;
            super.onDestroy();
        }
    }
}
