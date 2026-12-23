package com.mag.anyauto.car;

import android.content.ComponentName;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.MessageTemplate;
import androidx.car.app.model.Template;
import androidx.car.app.Session;
import androidx.car.app.connection.CarConnection;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.mag.anyauto.LauncherConfig;
import com.mag.anyauto.Mirror;
import com.mag.anyauto.Prefs;
import com.mag.anyauto.Shell;

/** One assigned target per Android Auto session. */
public final class AnySession extends Session {
    // Session teardown and projection loss can arrive in either order. Never treat a
    // hidden surface, Maps switch or session recreation as a disconnect on its own.
    static final class Disconnect implements DefaultLifecycleObserver, Observer<Integer> {
        final android.content.Context car;
        final Mirror session;
        final LiveData<Integer> connection;
        final Handler main = new Handler(Looper.getMainLooper());
        final Runnable timeout = () -> finish(0);
        boolean projected, offline, ending, done;
        int mode;

        Disconnect(android.content.Context car, Mirror session) {
            this.car = car;
            this.session = session;
            connection = new CarConnection(car.getApplicationContext()).getType();
            connection.observeForever(this);
        }

        @Override public void onChanged(Integer state) {
            if (state == null || done) return;
            if (state == CarConnection.CONNECTION_TYPE_PROJECTION) projected = true;
            offline = projected && state == CarConnection.CONNECTION_TYPE_NOT_CONNECTED;
            if (ending && offline) finish(mode);
        }

        @Override public void onDestroy(@NonNull LifecycleOwner owner) { end(); }

        void end() {
            if (done || ending) return;
            mode = Prefs.disconnectMode(car.getApplicationContext());
            ending = true;
            if (mode == 0 || !projected || offline) finish(offline ? mode : 0);
            else main.postDelayed(timeout, 1800);
        }

        private void finish(int action) {
            if (done) return;
            done = true;
            main.removeCallbacks(timeout);
            connection.removeObserver(this);
            session.release(action);
        }
    }

    private Mirror mirror;
    private MirrorScreen screen;

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        CarContext c = getCarContext();
        ComponentName target = LauncherConfig.resolve(c);
        if (target == null) {
            return new Screen(c) {
                @NonNull @Override public Template onGetTemplate() {
                    return new MessageTemplate.Builder("Install or enable " + LauncherConfig.target()
                            + " on your phone, then reopen this launcher.")
                            .setTitle("Target app unavailable")
                            .setHeaderAction(Action.APP_ICON).build();
                }
            };
        }
        Shell.init(c);
        mirror = new Mirror(c, () -> {
            if (screen != null) screen.invalidate();
        }, true);
        screen = new MirrorScreen(c, mirror);
        Disconnect observer = new Disconnect(c, mirror);
        getLifecycle().addObserver(observer);
        mirror.open(target);
        return screen;
    }
}
