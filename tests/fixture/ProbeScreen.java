package dev.aasm.fixture;
public final class ProbeScreen extends android.app.Activity {
    public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        android.widget.TextView v=new android.widget.TextView(this);
        v.setText(((Probe)getApplication()).ready ? R.string.ok : R.string.title);
        if (!getPackageName().equals("dev.aasm.fixture")) {
            try {
                Class<?> levels=Class.forName("androidx.car.app.versioning.CarAppApiLevels");
                int level=(Integer) levels.getMethod("getLatest").invoke(null);
                v.append(" / Car API "+level);
                Class<?> builder=Class.forName("androidx.car.app.model.CarIcon$Builder");
                Class<?> icon=Class.forName("androidx.core.graphics.drawable.AasmIconCompat");
                int resource=Class.forName("com.mag.anyauto.R$drawable").getField("ic_nav_bar").getInt(null);
                Object image=icon.getMethod("createWithResource",android.content.Context.class,int.class)
                        .invoke(null,this,resource);
                Object carIcon=builder.getMethod("build").invoke(builder.getConstructor(icon).newInstance(image));
                Class<?> bundler=Class.forName("androidx.car.app.serialization.Bundler");
                Object data=bundler.getMethod("toBundle",Object.class).invoke(null,carIcon);
                Object restored=bundler.getMethod("fromBundle",android.os.Bundle.class).invoke(null,data);
                if(restored==null) throw new IllegalStateException("Missing icon");
                v.append(" / Car icon OK");
                Class<?> observer=Class.forName("androidx.lifecycle.AasmDefaultLifecycleObserver");
                Class<?> base=Class.forName("androidx.lifecycle.LifecycleObserver");
                if (!base.isAssignableFrom(observer)) throw new IllegalStateException("Wrong observer");
                observer.getMethod("onCreate",Class.forName("androidx.lifecycle.LifecycleOwner"));
                v.append(" / Observer OK");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Android Auto version or icon test failed", e);
            }
        }
        v.setGravity(android.view.Gravity.CENTER);
        setContentView(v);
    }
}
