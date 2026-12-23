package com.mag.anyauto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.function.*;

public final class MainActivity extends Activity implements Shell.Listener {
    private static final int BG=0xff0b141f, CARD=0xff192635, CHIP=0xff26394b,
            ACCENT=0xff66e2c6, TEXT=0xfff4f8fc, SUB=0xffb2c1d1;
    private static final int[] HEIGHTS={0,360,480,720,1080,1440};
    private final Runnable carChanged=this::refresh;
    private LinearLayout body;
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b==null) routePhoneLaunch(getIntent());
        if (isFinishing()) return;
        Shell.init(this);
        if (getActionBar()!=null) getActionBar().hide();
        LinearLayout root=column();
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        LinearLayout header=row();
        header.setPadding(dp(6),dp(5),dp(14),dp(5));
        Button back=button("\u2190",false,v->backToManager());
        back.setTextSize(26);
        back.setContentDescription("Back to AAS Manager");
        back.setBackgroundColor(BG);
        header.addView(back,dp(50),dp(52));
        TextView name=text(getApplicationInfo().loadLabel(getPackageManager()).toString(),21,TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(name,weight());
        Button help=button("Help",false,v->startActivity(new Intent(this,HelpActivity.class)));
        help.setTextColor(ACCENT);
        help.setBackgroundColor(BG);
        header.addView(help);
        root.addView(header);
        ScrollView scroll=new ScrollView(this);
        body=column();
        body.setPadding(dp(16),0,dp(16),dp(28));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }

    private void backToManager() {
        Intent manager=Intent.makeMainActivity(new ComponentName("dev.aas.patcher","dev.aas.patcher.MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(manager); }
        catch (ActivityNotFoundException | SecurityException e) { toast("AAS Manager is unavailable."); }
        finish();
    }

    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show(); }
    private LinearLayout column() {
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    private LinearLayout row() {
        LinearLayout v=new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBaselineAligned(false);
        return v;
    }
    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0,-2,1); }
    private GradientDrawable box(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String title,int size,int color) {
        TextView v=new TextView(this);
        v.setText(title); v.setTextSize(size); v.setTextColor(color);
        return v;
    }
    private Button button(String label,boolean primary,View.OnClickListener click) {
        Button b=new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setMinWidth(0); b.setMinimumWidth(dp(48)); b.setMinHeight(dp(48));
        b.setPadding(dp(10),dp(6),dp(10),dp(6));
        b.setTextColor(primary?BG:TEXT);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x336b99b8),
                box(primary?ACCENT:CHIP,13),null));
        b.setOnClickListener(click);
        return b;
    }
    private void add(View v,int gap) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(gap); body.addView(v,lp);
    }
    private LinearLayout section(String label) {
        TextView heading=text(label,15,ACCENT);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        add(heading,20);
        LinearLayout panel=column();
        panel.setBackground(box(CARD,17));
        panel.setPadding(dp(15),dp(4),dp(15),dp(4));
        add(panel,8);
        return panel;
    }
    private LinearLayout setting(LinearLayout panel,String label,String caption) {
        if(panel.getChildCount()>0) {
            View line=new View(this);
            line.setBackgroundColor(0xff304053);
            panel.addView(line,-1,1);
        }
        LinearLayout r=row();
        r.setMinimumHeight(dp(56));
        r.setPadding(0,dp(10),0,dp(10));
        LinearLayout words=column();
        words.setPadding(0,0,dp(8),0);
        words.addView(text(label,16,TEXT));
        if(caption!=null) words.addView(text(caption,13,SUB));
        r.addView(words,weight());
        panel.addView(r);
        return r;
    }
    private void toggle(LinearLayout panel,String title,String note,boolean value,Consumer<Boolean> save) {
        LinearLayout r=setting(panel,title,note);
        Switch sw=new Switch(this);
        sw.setContentDescription(title);
        sw.setChecked(value);
        int[][] states={{android.R.attr.state_checked},{}};
        sw.setThumbTintList(new ColorStateList(states,new int[]{ACCENT,SUB}));
        sw.setTrackTintList(new ColorStateList(states,new int[]{0xff26685f,0xff405267}));
        sw.setOnCheckedChangeListener((b,on)->{ save.accept(on); Mirror.settingsChanged(); });
        r.addView(sw);
        r.setOnClickListener(v->sw.toggle());
    }
    private void choose(LinearLayout panel,String title,String[] names,int selected,IntConsumer save) {
        LinearLayout r=setting(panel,title,null);
        TextView value=text(names[selected]+"  \u203a",15,ACCENT);
        value.setMaxWidth(dp(158));
        value.setGravity(Gravity.END);
        r.addView(value);
        int[] current={selected};
        r.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(names,current[0],(dialog,i)->{
                    current[0]=i;
                    value.setText(names[i]+"  \u203a");
                    save.accept(i);
                    Mirror.settingsChanged();
                    dialog.dismiss();
                }).show());
    }

    private void timing(LinearLayout panel,String title,Prefs.Timing t) {
        int ms=t.value(this), selected=0;
        String[] labels=new String[t.values.length];
        for(int i=0;i<labels.length;i++) {
            labels[i]=t.values[i]+" ms"+(t.values[i]==t.fallback?" (default)":"");
            if(t.values[i]==ms) selected=i;
        }
        choose(panel,title,labels,selected,i->t.save(this,i));
    }

    private void refresh() {
        if (!resumed || isFinishing() || body==null) return;
        body.removeAllViews();
        Shell.State state=Shell.state();
        String name=Shell.managerLabel();
        boolean ready=state==Shell.State.READY && !Shell.rootOnOldAndroid();
        boolean inCar=Mirror.carShowing();
        String status;
        Button action=null;
        switch(state) {
            case NO_SHIZUKU:
                status="Shizuku is not installed";
                action=button("Get Shizuku",false,v->openStore()); break;
            case NOT_RUNNING:
                status=name+" is stopped";
                action=button("Open",false,v->openShizuku()); break;
            case OLD_SHIZUKU:
                status=name+" needs an update";
                action=button("Open",false,v->openShizuku()); break;
            case NO_PERMISSION:
                status=name+" permission needed";
                action=button("Allow",false,v->{pendingPermission=false; Shell.requestPermission();}); break;
            case CONNECTING: status="Connecting to "+name+"\u2026"; break;
            default:
                status=ready ? "\u2713  "+name+" is running" : "Start "+name+" with wireless debugging";
                if (!ready) action=button("Open",false,v->openShizuku());
        }
        LinearLayout info=row();
        info.addView(text(status,14,ready?ACCENT:0xffffcd8d),weight());
        if(action!=null) info.addView(action);
        add(info,6);

        ComponentName target=LauncherConfig.resolve(this);
        LinearLayout shortcuts=row();
        Button preview=button("Try",false,v->{
            if(Mirror.carShowing()) {toast("Try is unavailable during a car session."); return;}
            if(!ready) {toast("Connect Shizuku to use Try."); return;}
            startActivity(new Intent(this,PreviewActivity.class).putExtra(PreviewActivity.EXTRA_APP,target));
        });
        Button open=button("Open target",true,v->{
            Intent launch=LauncherConfig.launchIntent(this);
            try {
                if(launch!=null) startActivity(launch); else toast("Install the target app first.");
            } catch(ActivityNotFoundException | SecurityException e) {toast("Unable to open the target app.");}
        });
        preview.setEnabled(target!=null && !inCar && ready);
        if(!preview.isEnabled()) preview.setAlpha(.55f);
        open.setEnabled(target!=null);
        if(target==null) open.setAlpha(.55f);
        shortcuts.addView(preview,weight());
        shortcuts.addView(new Space(this),dp(10),1);
        shortcuts.addView(open,weight());
        add(shortcuts,14);
        if(target==null) add(text("Install "+LauncherConfig.target()+" on this phone.",14,SUB),8);
        else if(inCar) add(text("Try is unavailable while the car display is active.",14,SUB),8);
        boolean direct=LauncherConfig.direct();
        if (direct) add(text("Direct touch is active for this build. The car view fills the available surface and follows your press and release.",14,ACCENT),12);
        LinearLayout display=section("Display");
        if (!direct) {
            LinearLayout sizing=column();
            toggle(display,"Force full surface","Ignore split-screen bounds. A real split view may crop the app.",
                    Prefs.forceSurface(this),v->{
                        Prefs.setForceSurface(this,v);
                        sizing.setVisibility(v?View.GONE:View.VISIBLE);
                    });
            display.addView(sizing,-1,-2);
            sizing.setVisibility(Prefs.forceSurface(this)?View.GONE:View.VISIBLE);
            toggle(sizing,"Full screen in the car",null,Prefs.fullScreen(this),v->Prefs.setFullScreen(this,v));
        }
        if(Stretch.available()) toggle(display,"Stretch portrait apps",null,Prefs.stretchPortrait(this),v->{
            Prefs.setStretchPortrait(this,v); Stretch.syncLater(this);
        });
        int resolution=0;
        for(int i=0;i<HEIGHTS.length;i++) if(HEIGHTS[i]==Prefs.virtualHeight(this)) resolution=i;
        choose(display,"Resolution",new String[]{"Automatic","360p","480p","720p","1080p","1440p"},
                resolution,i->Prefs.setVirtualHeight(this,HEIGHTS[i]));
        toggle(display,"Allow phone screen blanking","The screen can go dark while the phone stays unlocked.",
                !Prefs.keepPhoneOn(this),v->Prefs.setKeepPhoneOn(this,!v));

        LinearLayout controls=section("Controls");
        choose(controls,"Keyboard",new String[]{"Car screen","Phone"},Prefs.keyboardOnCar(this)?0:1,
                i->Prefs.setKeyboardOnCar(this,i==0));
        LinearLayout overlays=column();
        toggle(controls,"Enable AAS overlays",direct ? "Off hides the sidebar and its button." : "Off hides the sidebar, Back arrow and pointer controls. Experimental. Restore here if Android Auto rejects the layout.",
                Prefs.overlays(this),v->{
                    Prefs.setOverlays(this,v);
                    overlays.setVisibility(v?View.VISIBLE:View.GONE);
                });
        controls.addView(overlays,-1,-2);
        overlays.setVisibility(Prefs.overlays(this)?View.VISIBLE:View.GONE);
        LinearLayout sidebar=column();
        toggle(overlays,"Enable sidebar","Turn off to hide the sidebar and its button.",Prefs.sidebarEnabled(this),v->{
            Prefs.setSidebarEnabled(this,v);
            sidebar.setVisibility(v?View.VISIBLE:View.GONE);
        });
        overlays.addView(sidebar,-1,-2);
        sidebar.setVisibility(Prefs.sidebarEnabled(this)?View.VISIBLE:View.GONE);
        toggle(sidebar,"Show sidebar",null,Prefs.navBar(this),v->Prefs.setNavBar(this,v));
        choose(sidebar,"Sidebar side",new String[]{"Left","Right"},Prefs.navRight(this)?1:0,
                i->Prefs.setNavRight(this,i==1));
        choose(sidebar,"Floating button location",new String[]{"Automatic","Top left","Top right","Bottom left","Bottom right"},
                Prefs.buttonLocation(this),i->Prefs.setButtonLocation(this,i));
        if (!direct) {
            timing(controls,"Tap duration",Prefs.Timing.TAP);
            timing(controls,"Scroll release delay",Prefs.Timing.RELEASE);
            toggle(overlays,"Pointer buttons (knob)",null,Prefs.pointerButtons(this),v->Prefs.setPointerButtons(this,v));
        }
        toggle(controls,"Touch timing diagnostics","Log forwarding times for taps and swipe starts. No touch coordinates.",
                Prefs.traceInput(this),v->Prefs.setTraceInput(this,v));

        LinearLayout session=section("Session");
        choose(session,"On phone launch",new String[]{"Open wrapper settings","Open target app","Open in Try mode"},
                Prefs.phoneLaunch(this),i->{ pendingTry=false; Prefs.setPhoneLaunch(this,i); });
        choose(session,"On AA disconnect",new String[]{"Return to phone","Minimize app","Close app"},
                Prefs.disconnectMode(this),i->Prefs.setDisconnectMode(this,i));
        add(text("Changes are saved automatically for this wrapper.",13,SUB),12);
        add(button("Reset to defaults",false,v->new AlertDialog.Builder(this)
                .setTitle("Reset to defaults?")
                .setMessage("Restore phone launch, display, controls and session settings from the last installed APK. Unsaved changes in AAS Manager are separate.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Reset",(dialog,which)->{
                    pendingTry=false;
                    LauncherConfig.applyProfile(this,true);
                    Mirror.settingsChanged();
                    Stretch.syncLater(this);
                    refresh();
                    toast("Installed defaults restored");
                }).show()),16);
    }
    private boolean pendingPermission;
    private boolean pendingTry;
    private boolean resumed;

    private void routePhoneLaunch(Intent intent) {
        pendingTry = false;
        pendingPermission = intent.getBooleanExtra("dev.aas.patcher.REQUEST_SHIZUKU", false)
                && "dev.aas.patcher".equals(getCallingPackage());
        if (!Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
        if (Prefs.phoneLaunch(this)==1) {
            Intent launch = LauncherConfig.launchIntent(this);
            if (launch == null) return;
            try {
                startActivity(launch);
                finish();
            } catch (android.content.ActivityNotFoundException | SecurityException ignored) {
                android.widget.Toast.makeText(this, "Cannot open the assigned app.", 1).show();
            }
        } else if (Prefs.phoneLaunch(this)==2) {
            pendingTry = !Mirror.carShowing() && LauncherConfig.resolve(this) != null;
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        routePhoneLaunch(intent);
    }

    private void requestWrapperAccess() {
        if (!pendingPermission || !resumed || isFinishing()) return;
        Shell.State state = Shell.state();
        // A cold launch may receive the Shizuku binder after the first resume.
        if (state == Shell.State.NO_SHIZUKU || state == Shell.State.NOT_RUNNING) return;
        pendingPermission = false;
        if (state == Shell.State.NO_PERMISSION) Shell.requestPermission();
        else if (state == Shell.State.CONNECTING || state == Shell.State.READY)
            android.widget.Toast.makeText(this, "Shizuku access already allowed", 0).show();
    }

    private boolean startPendingTry() {
        if (!pendingTry || !resumed || isFinishing()) return false;
        if (Mirror.carShowing()) pendingTry = false;
        if (!pendingTry || Shell.state() != Shell.State.READY) return false;
        pendingTry = false;
        android.content.ComponentName target = LauncherConfig.resolve(this);
        if (target == null) return false;
        startActivity(new Intent(this, PreviewActivity.class).putExtra(PreviewActivity.EXTRA_APP, target));
        finish();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        resumed = true;
        Shell.addListener(this);
        Mirror.addCarListener(carChanged);
        Shell.connect();
        requestWrapperAccess();
        if (startPendingTry() || isFinishing()) return;
        refresh();
    }

    @Override
    protected void onPause() {
        resumed = false;
        Shell.removeListener(this);
        Mirror.removeCarListener(carChanged);
        super.onPause();
    }

    @Override
    public void onShellChanged() {
        requestWrapperAccess();
        if (!startPendingTry()) refresh();
    }

    static final String UNKNOWNAUTO = "com.mag.unknownauto";
    static final String UNKNOWNAUTO_RELEASES = "https://github.com/GitMag/UnknownAuto/releases/latest";
    private void openStore() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Shell.SHIZUKU_PACKAGE)));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        }
    }

    private void openShizuku() {
        String pkg = Shell.manager();
        Intent i = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) startActivity(i);
        else openStore();
    }

    static boolean isUnknownAutoInstalled(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO) != null;
    }

    static String unknownAutoLabel(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO) != null ? "Open UnknownAuto" : "Get UnknownAuto";
    }

    static void openUnknownAuto(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse(UNKNOWNAUTO_RELEASES));
        c.startActivity(i);
    }

}
