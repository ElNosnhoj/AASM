package dev.aas.patcher

import android.app.*
import android.os.Bundle
import android.view.*
import android.widget.*
import android.graphics.*
import android.graphics.drawable.*
import android.content.*
import android.net.Uri
import android.text.InputType
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.*
import java.util.zip.ZipFile
import java.util.concurrent.Executors

private const val APK = 1
private const val IMAGE = 2
private const val SAVE = 3
private val mint = Color.rgb(102,226,198)
private val muted = Color.rgb(178,191,205)
private val bg = Color.rgb(12,20,31)
private val card = Color.rgb(26,38,53)
// Profiles store the original inverse setting so existing wrappers remain compatible.
private fun optionValue(key:String, value:Boolean) = if (key=="keep_phone_on") !value else value

private val defaults = linkedMapOf(
    "full_screen" to ("Full screen in the car" to true),
    "stretch_portrait" to ("Stretch portrait apps (Android 15+)" to true),
    "keep_phone_on" to ("Allow phone screen blanking" to false),
    "keyboard_on_car" to ("Keyboard on car screen" to true),
    "aas_overlays" to ("Enable AAS overlays" to true),
    "sidebar_enabled" to ("Enable sidebar" to true),
    "nav_bar" to ("Show sidebar" to false),
    "nav_right" to ("Sidebar on right" to false),
    "pointer_buttons" to ("Pointer buttons (knob)" to false),
)
private val heights = listOf(0,360,480,720,1080,1440)
private data class Target(val pkg:String,val title:String,val icon:Drawable,val apk:File?=null)

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private var draftApk:File?=null
    private var editMode = false
    private var export: File? = null
    private var icon: Bitmap? = null
    private var original: Bitmap? = null
    private var preview: ImageView? = null
    private var busy = false
    private val dp get() = resources.displayMetrics.density
    private fun px(i:Int) = (i*dp).toInt()
    private fun box(color:Int,r:Int=16) = GradientDrawable().apply {
        setColor(color); cornerRadius=px(r).toFloat()
    }
    private fun <T:View> LinearLayout.add(v:T, w:Int=-1,h:Int=-2, top:Int=8, weight:Float=0f):T {
        addView(v,LinearLayout.LayoutParams(if(w>0) px(w) else w,if(h>0) px(h) else h,weight)
            .apply { topMargin=if(this@add.orientation==LinearLayout.HORIZONTAL) 0 else px(top) })
        return v
    }
    // Spacing belongs above the whole row. A top margin on a vertically centered
    // child shifts its bottom edge outside the measured row.
    private fun LinearLayout.row(top:Int=10)=add(LinearLayout(this@MainActivity).apply {
        orientation=LinearLayout.HORIZONTAL
        gravity=Gravity.CENTER_VERTICAL
        isBaselineAligned=false
    },top=top)
    private fun LinearLayout.panel()=add(LinearLayout(this@MainActivity).apply {
        orientation=LinearLayout.VERTICAL; background=box(card); setPadding(px(16),px(10),px(16),px(16))
    },top=14)
    private fun LinearLayout.txt(s:String,size:Int=14,color:Int=muted,weight:Float=0f)=
        add(TextView(this@MainActivity).apply {
            text=s; textSize=size.toFloat(); setTextColor(color)
            if(size>=18) typeface=Typeface.DEFAULT_BOLD
            setLineSpacing(px(2).toFloat(),1f)
        },if(weight>0) 0 else -1,weight=weight)
    private fun LinearLayout.btn(s:String,primary:Boolean=false,half:Boolean=false,fn:()->Unit): Button {
        val b=Button(this@MainActivity).apply {
            text=s; isAllCaps=false; textSize=14f
            minWidth=0; minimumWidth=0; minHeight=px(52); setPadding(px(6),px(8),px(6),px(8))
            background=box(if(primary) mint else Color.rgb(39,57,75),12)
            setTextColor(if(primary) bg else Color.WHITE)
            setOnClickListener { if(!busy) fn() }
        }
        if(half && childCount>0) add(Space(context),6,1)
        return add(b,if(half)0 else -1,-2,10,if(half)1f else 0f)
    }
    private fun LinearLayout.field(label:String,value:String)=run {
        txt(label,13,mint)
        add(EditText(this@MainActivity).apply {
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine=true; textSize=16f; setText(value)
        },top=0)
    }
    private fun note(s:String) = Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    private fun fail(e:Exception) {
        android.util.Log.e("AASManager","Operation failed",e)
        AlertDialog.Builder(this).setTitle("Couldn't complete this step")
            .setMessage(e.message ?: e.javaClass.simpleName).setPositiveButton("OK",null).show()
    }
    private fun <T> task(job:()->T, done:(T)->Unit) {
        if(busy)return
        busy=true
        val loading=AlertDialog.Builder(this).setMessage("Working...").setCancelable(false).show()
        worker.execute {
            val result=runCatching(job)
            runOnUiThread {
                busy=false
                if (!isDestroyed) {
                    loading.dismiss()
                    try { done(result.getOrThrow()) } catch(e:Exception){ fail(e) }
                }
            }
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        scroll=ScrollView(this).apply {setBackgroundColor(bg)}
        body=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(px(18),px(14),px(18),px(36))
        }
        scroll.addView(body)
        scroll.setOnApplyWindowInsetsListener { view, ins ->
            view.setPadding(ins.systemWindowInsetLeft,ins.systemWindowInsetTop,ins.systemWindowInsetRight,ins.systemWindowInsetBottom)
            ins
        }
        setContentView(scroll)
        home()
    }
    private val checks=Executors.newSingleThreadExecutor()
    private var refreshEditor:(()->Unit)?=null
    private val cards=mutableListOf<StatusCard>()
    private var generation=0
    private data class StatusCard(val pkg:String,val target:String,val version:Int,
        val wrapperLine:TextView,val targetLine:TextView,val grantLine:TextView,val carLine:TextView,
        val grant:Button,val settings:Button,val integrated:Boolean,val trash:ImageButton)
    private fun refreshCards() {
        val token=++generation
        val snapshot=cards.toList()
        if(snapshot.isEmpty()) return
        snapshot.forEach { it.trash.visibility=View.GONE }
        checks.execute {
            for(c in snapshot) {
                val state=readStatus(packageManager,c.pkg,c.target,c.version)
                runOnUiThread {
                    if(token!=generation || isDestroyed || isFinishing) return@runOnUiThread
                    fun line(view:TextView,label:String,ok:Boolean) {
                        view.text=label
                        view.setTextColor(if(ok) mint else muted)
                    }
                    line(c.wrapperLine,state.wrapper,state.installed)
                    if(c.integrated) line(c.targetLine,"Integrated APK (experimental)",true) else line(c.targetLine,state.target,state.hasTarget)
                    line(c.grantLine,state.permission,state.allowed)
                    line(c.carLine,state.source,state.play)
                    c.trash.visibility=if(state.missing) View.VISIBLE else View.GONE
                    c.grant.visibility=if(state.canRequest) View.VISIBLE else View.GONE
                    listOf(c.settings,c.grant).forEach {
                        it.isEnabled=state.installed
                        it.alpha=if(state.installed) 1f else .5f
                    }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); refreshCards(); refreshEditor?.invoke() }
    override fun onDestroy() { if(!busy) draftApk?.delete(); generation++; checks.shutdownNow(); worker.shutdown(); super.onDestroy() }
    @Deprecated("legacy navigation")
    override fun onBackPressed() { if(editMode) home() else finish() }
    private fun clear() {
        draftApk?.delete(); draftApk=null
        refreshEditor=null
        generation++; cards.clear()
        body.removeAllViews(); scroll.scrollTo(0,0); preview=null
    }
    private fun home() {
        clear(); editMode=false
        body.txt("AAS Manager",30,Color.WHITE)
        body.txt("Create a dedicated launcher for Android Auto. Standalone launchers require the target app to stay installed. Import a single APK to try experimental integration.")
        body.btn("+  Choose installed app",true){ installed() }
        body.row().apply {
            btn("Import APK",half=true){ pick(APK) }
            btn("Enter package",half=true){ editor(null) }
        }
        val files=outputDir().listFiles().orEmpty().filter { it.extension=="apk" }.sortedByDescending { it.lastModified() }
        body.txt("My wrappers",20,Color.WHITE)
        if(files.isEmpty()) body.panel().txt("Your launchers will appear here. The original app stays installed and unchanged.")
        files.forEach { file ->
            val cfg=runCatching { profile(file) }.getOrNull() ?: return@forEach
            val bmp=readIcon(file)
            body.panel().apply {
                val trash=ImageButton(context).apply {
                    visibility=View.GONE
                    contentDescription="Remove "+cfg.getString("title")
                    setImageResource(R.drawable.ic_trash)
                    setBackgroundResource(android.R.drawable.list_selector_background)
                    setOnClickListener { if(!busy) confirmRemoval(file,cfg) }
                }
                row(top=8).apply {
                    add(ImageView(context).apply{setImageBitmap(bmp)},48,48)
                    add(Space(context),12,1)
                    txt(cfg.getString("title"),19,Color.WHITE,1f)
                    add(trash,48,48)
                }
                txt(cfg.getString("package")+"   /   v"+cfg.getInt("version"),12)
                if(cfg.optBoolean("direct")) txt("Direct Touch",13,mint) else txt("Legacy",13)
                txt((if(cfg.optBoolean("integrated")) "Includes " else "Opens ")+cfg.getString("target"),13)
                val pkg=cfg.getString("package")
                val wrapperLine=txt("Checking installation...",14)
                val targetLine=txt("Checking target...",14)
                val grantLine=txt("Checking Shizuku...",14)
                val carLine=txt("Checking car install source...",14)
                row().apply {
                    val grant=btn("Allow Shizuku",half=true){ openWrapper(pkg,true) }
                    grant.visibility=View.GONE
                    (grant.layoutParams as LinearLayout.LayoutParams).marginEnd=px(6)
                    val settings=btn("Open settings"){ openWrapper(pkg,false) }
                    settings.layoutParams=LinearLayout.LayoutParams(0,-2,1f)
                    cards.add(StatusCard(pkg,cfg.getString("target"),cfg.getInt("version"),
                        wrapperLine,targetLine,grantLine,carLine,grant,settings,cfg.optBoolean("integrated"),trash))
                }
                row().apply {
                    btn("Rebuild",half=true){ editor(null,cfg,bmp) }
                    btn("Export",half=true){
                        export=file
                        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/vnd.android.package-archive").putExtra(Intent.EXTRA_TITLE,file.name),SAVE)
                    }
                    btn("Install",true,true){ installWrapper(file) }
                }
            }
        }
        fun recommend(prefix:String, name:String, address:String) {
            val recommendation="$prefix $name."
            body.txt(recommendation,14).apply {
                val link=object:android.text.style.ClickableSpan() {
                    override fun onClick(widget:View) {
                        val url=Uri.parse(address)
                        val view=Intent(Intent.ACTION_VIEW,url).addCategory(Intent.CATEGORY_BROWSABLE)
                        val browser=Intent(Intent.ACTION_VIEW,Uri.parse("https://example.org/"))
                            .addCategory(Intent.CATEGORY_BROWSABLE).resolveActivity(packageManager)
                        if(browser!=null && browser.packageName!="android") view.setPackage(browser.packageName)
                        try { startActivity(view) }
                        catch(e:ActivityNotFoundException) { note("No browser available to open the releases page.") }
                    }
                }
                text=android.text.SpannableString(recommendation).apply {
                    val start=recommendation.indexOf(name)
                    setSpan(link,start,start+name.length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                setLinkTextColor(mint)
                movementMethod=android.text.method.LinkMovementMethod.getInstance()
                setPadding(0,px(8),0,px(8))
            }
        }
        recommend("For Android Auto, we recommend installing wrappers with", "AAEnabler",
            "https://github.com/malebuffy/AAEnabler/releases")
        recommend("For Shizuku access, we recommend", "Shizuku Next",
            "https://github.com/rushiranpise/Shizuku-Next/releases")
        if(files.isNotEmpty()) body.txt("The install source cannot confirm Android Auto visibility. Shizuku shows saved permission, not whether the service is running.",13)
        if(!isFinishing) refreshCards()
        body.txt("Signing keys stay on this device. Clearing manager data or uninstalling it removes the keys needed for future updates.",13)
        body.txt("\u2665  Buy me a Ko-fi.",16,mint).apply {
            gravity=Gravity.CENTER
            minHeight=px(48)
            typeface=Typeface.DEFAULT_BOLD
            setOnClickListener {
                val link=Intent(Intent.ACTION_VIEW,Uri.parse("https://ko-fi.com/nosnhoj"))
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                try { startActivity(link) }
                catch(e:ActivityNotFoundException) { note("No browser available to open Ko-fi.") }
            }
        }
        val version=packageManager.getPackageInfo(packageName,0).versionName
        body.txt("Nosnhoj \u2022 v$version",13,muted).apply {
            gravity=Gravity.CENTER
            (layoutParams as LinearLayout.LayoutParams).topMargin=0
        }
    }
    private fun confirmRemoval(file:File,cfg:JSONObject) {
        val pkg=cfg.getString("package")
        val integrated=cfg.optBoolean("integrated")
        val extra=if(integrated) " and the private copy of the imported APK" else ""
        AlertDialog.Builder(this)
            .setTitle("Remove "+cfg.getString("title")+"?")
            .setMessage("This deletes the generated APK, saved settings$extra from AASM. Signing keys, exported files and installed apps are kept.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Remove") { _,_ ->
                task({
                    require(pkgPattern.matches(pkg) && file==File(outputDir(),"$pkg.apk"))
                    val current=profile(file)
                    check(current.getString("package")==pkg && current.getInt("version")==cfg.getInt("version")) {
                        "This wrapper changed. Reopen My wrappers and try again."
                    }
                    val state=readStatus(packageManager,pkg,current.getString("target"),current.getInt("version"))
                    check(state.missing) { "Cannot remove a wrapper while installed or its status is unknown." }
                    val source=integratedSource(pkg)
                    if(integrated && source.exists()) check(source.delete()) { "Could not remove the private APK copy." }
                    check(file.delete()) { "Could not remove the saved wrapper." }
                }) { home(); note("Wrapper removed") }
            }.show()
    }

    private fun openWrapper(pkg:String, permission:Boolean) {
        // Match the wrapper's MAIN filter without LAUNCHER so phone shortcuts stay inactive.
        val intent=Intent(Intent.ACTION_MAIN).setClassName(pkg,"com.mag.anyauto.MainActivity")
            .putExtra("dev.aas.patcher.REQUEST_SHIZUKU",permission)
        try {
            if(permission) startActivityForResult(intent,4) else startActivity(intent)
        } catch(e:android.content.ActivityNotFoundException) {
            note("Install this wrapper first.")
        } catch(e:SecurityException){ fail(e) }
    }
    private fun installWrapper(file:File) {
        try {
            val uri=FileProvider.getUriForFile(this,"$packageName.files",file)
            val view=Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(view,"Install via"))
        } catch(e:Exception){ fail(e) }
    }
    private fun installed() {
        val launcher=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        task({
            packageManager.queryIntentActivities(launcher,0).filter { it.activityInfo.packageName!=packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        }) { entries ->
            val search=EditText(this).apply { hint="Search apps"; isSingleLine=true }
            val list=ListView(this)
            var filtered=entries
            val labels=entries.associateWith { it.loadLabel(packageManager).toString()+"\n"+it.activityInfo.packageName }
            fun filter(q:String) {
                filtered=entries.filter { labels.getValue(it).contains(q,true) }
                list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,filtered.map {labels.getValue(it)})
            }
            filter("")
            search.addTextChangedListener(object:android.text.TextWatcher {
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){ filter(s.toString()) }
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                override fun afterTextChanged(s:android.text.Editable?){}
            })
            val pane=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;add(search);add(list,-1,0,0,1f)}
            val dialog=AlertDialog.Builder(this).setTitle("Choose target").setView(pane).setNegativeButton("Cancel",null).show()
            list.setOnItemClickListener { _,_,i,_ ->
                val a=filtered[i];dialog.dismiss()
                editor(Target(a.activityInfo.packageName,a.loadLabel(packageManager).toString(),a.loadIcon(packageManager)))
            }
        }
    }
    private fun raster(d:Drawable):Bitmap {
        val bmp=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
        d.setBounds(0,0,256,256);d.draw(Canvas(bmp))
        return bmp
    }
    private fun readIcon(file:File)=ZipFile(file).use { z ->
        z.getInputStream(z.getEntry(INTEGRATED_ICON)?:z.getEntry(ICON_PATH)).use { BitmapFactory.decodeStream(it)!! }
    }
    private fun pick(code:Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(if(code==IMAGE)"image/*" else "*/*"),code)
    }
    @Deprecated("Activity results")
    override fun onActivityResult(request:Int,result:Int,data:Intent?) {
        super.onActivityResult(request,result,data)
        val uri=data?.data ?: return
        if(result!=RESULT_OK)return
        when(request){
            SAVE -> {
                val file=export ?: return note("Select Export again.")
                task({file.inputStream().use { input -> requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { input.copyTo(it) } }}) {
                    note("APK exported")
                }
            }
            IMAGE -> task({
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)){ decoder,_,_ ->
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSize(256,256)
                }
            }) {icon=it; preview?.setImageBitmap(it)}
            APK -> task({
                val file=File.createTempFile("source",".apk",cacheDir)
                try {
                    requireNotNull(contentResolver.openInputStream(uri)).use { input -> file.outputStream().use { input.copyTo(it) } }
                    val info=requireNotNull(packageManager.getPackageArchiveInfo(file.path,0)) { "Select a complete APK file." }
                    val app=requireNotNull(info.applicationInfo)
                    app.sourceDir=file.path; app.publicSourceDir=file.path
                    Target(info.packageName,app.loadLabel(packageManager).toString(),app.loadIcon(packageManager),file)
                } catch(e:Exception) {file.delete();throw e}
            }) {editor(it)}
        }
    }
    private fun editor(target:Target?, saved:JSONObject?=null, previous:Bitmap?=null) {
        clear();editMode=true;draftApk=target?.apk
        val old=saved?.optString("package")
        val assigned=target?.pkg ?: saved?.optString("target").orEmpty()
        val opts=saved?.getJSONObject("options") ?: JSONObject()
        body.row(top=8).apply {
            txt(if(old==null)"New wrapper" else "Rebuild wrapper",25,Color.WHITE,1f)
            add(Button(context).apply {
                text="Cancel";isAllCaps=false;setOnClickListener {home()}
            },92,48)
        }
        val meta=body.panel()
        val integrated=Switch(this).apply {
            text="Integrated mode (experimental)"
            isChecked=saved?.optBoolean("integrated")==true
            isEnabled=old==null
            minHeight=px(48)
        }
        if(target?.apk!=null || integrated.isChecked) {
            meta.add(integrated)
            meta.txt("One app with shared permissions. Only use trusted APKs you may modify. Granting Shizuku also grants access to the included app. AASM keeps a private copy for rebuilds. Some apps will not run after repackaging.",13)
        }
        val directAvailable=assets.list("")?.toSet()?.containsAll(listOf("direct-launcher.bin","direct-integrated.bin"))==true
        val direct=Switch(this).apply {
            text="Direct Touch"
            isChecked=directAvailable && (saved?.optBoolean("direct",true) ?: true)
            isEnabled=directAvailable
            minHeight=px(48)
        }
        meta.add(direct)
        meta.txt(if(directAvailable) "If your head unit has trouble with Direct Touch, turn it off and rebuild to use Legacy."
            else "This manager build includes only Legacy. Rebuilding will use Legacy.",13)
        val targetId=meta.field("Target package",assigned)
        targetId.isEnabled=assigned.isEmpty()
        val title=meta.field("Launcher name",target?.title ?: saved?.getString("title").orEmpty())
        val pkg=meta.field("Wrapper package",old ?: if(assigned.isEmpty())"" else "dev.aas.launch.$assigned")
        pkg.isEnabled=old==null
        if(target?.apk!=null) integrated.setOnCheckedChangeListener { _,on ->
            if(pkg.text.toString() in listOf("dev.aas.launch.$assigned","dev.aas.integrated.$assigned"))
                pkg.setText(if(on) "dev.aas.integrated.$assigned" else "dev.aas.launch.$assigned")
            if(title.text.toString()==target.title || title.text.toString()=="${target.title} AAS")
                title.setText(if(on) "${target.title} AAS" else target.title)
        }
        if(old!=null) meta.txt("The package stays fixed for updates.",12)
        original=target?.let { raster(it.icon) } ?: runCatching {
            raster(packageManager.getApplicationIcon(assigned))
        }.getOrNull()
        icon=previous ?: original ?: raster(packageManager.defaultActivityIcon)
        meta.row().apply {
            preview=add(ImageView(context).apply{setImageBitmap(icon)},56,56)
            add(Space(context),8,1)
            btn("Custom icon",half=true){pick(IMAGE)}
            btn("Original",half=true){
                val name=targetId.text.toString().trim()
                val reset=original ?: runCatching {raster(packageManager.getApplicationIcon(name))}.getOrNull()
                if(reset==null)note("Install the target or import its APK to get its icon.")
                else {icon=reset;preview?.setImageBitmap(reset)}
            }
        }
        body.txt("Launcher settings",19,Color.WHITE)
        val syncPanel=if(old!=null) body.panel() else null
        val panel=body.panel()
        panel.txt("On phone launch",13,mint)
        val phone=panel.add(Spinner(this),h=48)
        phone.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf("Open wrapper settings","Open target app","Open in Try mode"))
        // Preserve the old pair of mutually exclusive switches when rebuilding a saved APK.
        val legacyPhone=when {
            opts.optBoolean("phone_target")->1
            opts.optBoolean("phone_try")->2
            else->0
        }
        phone.setSelection(opts.optInt("phone_launch",legacyPhone).coerceIn(0,2))
        val switches=defaults.mapValues { (key,pair) ->
            panel.add(Switch(this).apply {
                text=pair.first; textSize=15f
                isChecked=optionValue(key,opts.optBoolean(key,pair.second))
                minHeight=px(48)
                switchPadding=px(8)
            },top=0)
        }
        val locationLabel=panel.txt("Floating button location",13,mint)
        val location=panel.add(Spinner(this),h=48)
        location.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf("Automatic","Top left","Top right","Bottom left","Bottom right"))
        location.setSelection(opts.optInt("button_location",0).coerceIn(0,4))
        fun showControls() {
            val overlays=switches.getValue("aas_overlays").isChecked
            val sidebar=overlays && switches.getValue("sidebar_enabled").isChecked
            switches.getValue("sidebar_enabled").visibility=if(overlays) View.VISIBLE else View.GONE
            switches.getValue("pointer_buttons").visibility=if(overlays && !direct.isChecked) View.VISIBLE else View.GONE
            val visibility=if(sidebar) View.VISIBLE else View.GONE
            switches.getValue("nav_bar").visibility=visibility
            switches.getValue("nav_right").visibility=visibility
            locationLabel.visibility=visibility
            location.visibility=visibility
        }
        showControls()
        direct.setOnCheckedChangeListener { _,_->showControls() }
        switches.values.forEach { it.setOnCheckedChangeListener { _,_->showControls() } }
        panel.txt("On AA disconnect",13,mint)
        val disconnect=panel.add(Spinner(this),h=48)
        disconnect.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf("Return to phone","Minimize app","Close app"))
        disconnect.setSelection(opts.optInt("disconnect_mode",if(saved==null) 1 else 0).coerceIn(0,2))
        panel.txt("Minimize keeps the task in Recents. Close removes it and may stop playback.",13)
        panel.txt("Display resolution",13,mint)
        val height=panel.add(Spinner(this),h=48)
        height.adapter=ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            heights.map { if(it==0)"Automatic" else "${it}p" })
        height.setSelection(heights.indexOf(opts.optInt("virtual_height")).coerceAtLeast(0))
        panel.txt("Blanking can darken the phone without locking it. Turn it off to keep the phone screen lit. Using the phone keyboard keeps the screen lit. Use only while parked. Shizuku must be running.",13)
        if(old!=null && syncPanel!=null) setupSync(old,syncPanel,switches,disconnect,height,phone,location,::showControls)
        val footer=body.row()
        footer.btn("Cancel",half=true){ home() }
        footer.btn(if(old==null)"Generate APK" else "Build update",true,true) {
            val assignedPkg=targetId.text.toString().trim()
            val id=pkg.text.toString().trim().ifBlank { "dev.aas.launch.$assignedPkg" }
            val name=title.text.toString().trim().ifBlank { assignedPkg.substringAfterLast('.') }
            if(old==null && pkgPattern.matches(id) && File(outputDir(),"$id.apk").exists()) {
                note("This wrapper exists. Rebuild it or choose a different ID.")
                return@btn
            }
            val options=JSONObject()
            switches.forEach { (k,v) -> options.put(k,optionValue(k,v.isChecked)) }
            options.put("button_location",location.selectedItemPosition)
            options.put("phone_launch",phone.selectedItemPosition)
            options.put("disconnect_mode",disconnect.selectedItemPosition)
            options.put("virtual_height",heights[height.selectedItemPosition])
            val config=JSONObject().put("package",id).put("title",name).put("target",assignedPkg).put("options",options)
            val image=requireNotNull(icon)
            config.put("integrated",integrated.isChecked)
            config.put("direct",direct.isChecked)
            val inputApk=target?.apk
            task({
                val bytes=ByteArrayOutputStream()
                check(image.compress(Bitmap.CompressFormat.PNG,100,bytes))
                generate(config,bytes.toByteArray(),inputApk)
            }) { home(); note("$name is ready. Choose Install or Export.") }
        }
    }
    private fun setupSync(pkg:String,panel:LinearLayout,switches:Map<String,Switch>,
                          disconnect:Spinner,height:Spinner,phone:Spinner,location:Spinner,showControls:()->Unit) {
        val status=panel.txt("Checking runtime settings...",14)
        val keys=switches.keys
        var live:Map<String,String>?=null
        var fetching=false
        var revision=0
        fun differences(values:Map<String,String>):Int {
            var count=keys.count { it in values && optionValue(it,switches.getValue(it).isChecked).toString()!=values[it] }
            if("button_location" in values && values["button_location"]!=location.selectedItemPosition.toString()) count++
            if("phone_launch" in values && values["phone_launch"]!=phone.selectedItemPosition.toString()) count++
            if(values["disconnect_mode"]!=disconnect.selectedItemPosition.toString()) count++
            if(values["virtual_height"]!=heights.getOrNull(height.selectedItemPosition)?.toString()) count++
            return count
        }
        lateinit var sync:Button
        fun update() {
            val values=live ?: return
            val count=differences(values)
            status.text=if(count==0) "Settings match" else "Runtime settings differ ($count)"
            if("button_location" !in values) status.append(". Update the wrapper once to sync overlay settings.")
            if("phone_launch" !in values) status.append(". Rebuild and install once to sync phone launch.")
            status.setTextColor(if(count==0) mint else Color.rgb(255,193,104))
            sync.isEnabled=count>0 && !fetching
            sync.alpha=if(sync.isEnabled) 1f else .55f
        }
        fun read(import:Boolean) {
            val seq=++revision
            fetching=true
            sync.isEnabled=false
            sync.alpha=.55f
            status.text="Checking runtime settings..."
            status.setTextColor(muted)
            checks.execute {
                val installed=runCatching { packageManager.getPackageInfo(pkg,0) }.isSuccess
                val values=if(!installed) null else runCatching {
                    val uri=Uri.parse("content://$pkg.aasm.runtime/settings")
                    val result=mutableMapOf<String,String>()
                    requireNotNull(contentResolver.query(uri,null,null,null,null)).use { rows ->
                        while(rows.moveToNext()) result[rows.getString(0)]=rows.getString(1)
                    }
                    result["button_location"]?.let { require(it.toInt() in 0..4) }
                    require(keys.all { (it in listOf("aas_overlays","sidebar_enabled") && it !in result) || result[it]=="true" || result[it]=="false" })
                    require(result.getValue("virtual_height").toInt() in heights)
                    result["phone_launch"]?.let { require(it.toInt() in 0..2) }
                    require(result.getValue("disconnect_mode").toInt() in 0..2)
                    result
                }.getOrNull()
                runOnUiThread {
                    if(seq!=revision || isDestroyed || isFinishing || !editMode || !panel.isAttachedToWindow) return@runOnUiThread
                    fetching=false
                    live=values
                    if(values==null) {
                        status.text=if(!installed) "Wrapper not installed" else "Sync unavailable. Build and install an updated wrapper first."
                        return@runOnUiThread
                    }
                    if(import) {
                        values["button_location"]?.let { location.setSelection(it.toInt()) }
                        for(key in keys) if(key in values) switches.getValue(key).isChecked=optionValue(key,values[key].toBoolean())
                        values["phone_launch"]?.let { phone.setSelection(it.toInt()) }
                        disconnect.setSelection(values.getValue("disconnect_mode").toInt())
                        height.setSelection(heights.indexOf(values.getValue("virtual_height").toInt()))
                        note("Imported into this draft. Build update to save.")
                    }
                    update()
                }
            }
        }
        sync=panel.btn("Sync from runtime"){ read(true) }
        panel.txt("Copies phone launch, display, controls and session settings into this draft. Build update saves them. Cancel discards them.",13)
        keys.forEach { key -> switches.getValue(key).setOnCheckedChangeListener { _,_->showControls(); update() } }
        val listener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){ update() }
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        }
        location.onItemSelectedListener=listener
        phone.onItemSelectedListener=listener
        height.onItemSelectedListener=listener
        disconnect.onItemSelectedListener=listener
        refreshEditor={read(false)}
        read(false)
    }
}
