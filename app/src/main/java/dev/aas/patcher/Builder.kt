package dev.aas.patcher

import android.content.Context
import com.android.apksig.ApkSigner
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlElement
import com.reandroid.arsc.value.ValueType
import java.io.*
import java.util.Properties
import java.util.zip.*
import org.json.JSONObject

const val BASE = "com.mag.anyauto"
val pkgPattern = Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+""")
const val ICON_PATH = "res/GX.png"

fun Context.outputDir() = File(filesDir, "launchers").apply { mkdirs() }

fun profile(file: File) = ZipFile(file).use {
    JSONObject(it.getInputStream(it.getEntry("assets/launcher.json")).bufferedReader().readText())
}

internal fun ZipOutputStream.addBytes(name:String, bytes:ByteArray, stored:Boolean=false) {
    val entry = ZipEntry(name)
    if (stored) {
        entry.method=ZipEntry.STORED
        entry.size=bytes.size.toLong()
        entry.compressedSize=entry.size
        entry.crc=CRC32().apply { update(bytes) }.value
    }
    putNextEntry(entry)
    write(bytes)
    closeEntry()
}

internal fun renameComponents(doc:AndroidManifestBlock,original:String,pkg:String) {
    val it = doc.recursiveElements()
    while (it.hasNext()) {
        val element = it.next() as? ResXmlElement ?: continue
        for (key in listOf("authorities","name","permission","readPermission","writePermission","taskAffinity")) {
            if (key=="name" && !element.equalsName("permission") && !element.equalsName("uses-permission")) continue
            val attr = element.searchAttributeByName(key) ?: continue
            if (attr.valueType != ValueType.STRING) continue
            val old = attr.valueAsString ?: continue
            if (old.startsWith(original+".")) attr.setValueAsString(pkg+old.removePrefix(original))
        }
    }
}

internal fun patch(data: ByteArray, pkg: String, title: String, version: Int): ByteArray {
    val doc = AndroidManifestBlock.load(data.inputStream())
    require(doc.packageName == BASE)
    doc.ensureFullClassNames()
    renameComponents(doc,BASE,pkg)
    val it = doc.recursiveElements()
    while (it.hasNext()) {
        val element = it.next() as? ResXmlElement ?: continue
        if (element.equalsName("service")) {
            val attr = element.searchAttributeByName("name")
            if (attr != null && attr.valueAsString == DIRECT_TEMPLATE) attr.setValueAsString(directName(pkg))
        }
        if (element.equalsName("application") || element.equalsName("service") &&
            element.searchAttributeByName("name")?.valueAsString?.endsWith(".AnyAutoService")==true) {
            element.getOrCreateAndroidAttribute("label",0x01010001).setValueAsString(title)
        }
    }
    doc.setPackageName(pkg)
    doc.setVersionCode(version)
    doc.setVersionName("0.17."+version)
    doc.refresh()
    return doc.bytes
}

internal fun Context.integratedSource(id:String)=File(filesDir,"integrated/$id.apk")

fun Context.generate(config: JSONObject, png: ByteArray, source:File?=null): File {
    val pkg = config.getString("package")
    val target = config.getString("target")
    val title = config.getString("title")
    require(pkgPattern.matches(pkg) && pkg.length<=210 && pkg !in setOf(BASE, packageName, target)) {
        "Use a unique wrapper ID, for example dev.aas.launch.nuvio."
    }
    require(pkgPattern.matches(target) && target.length<=223 && target!=packageName) { "Enter the target app package." }
    require(title.isNotBlank() && title.length<=64 && title.none { it.isISOControl() }) { "Enter a launcher name up to 64 characters." }
    val file = File(outputDir(), "$pkg.apk")
    val previous = if (file.exists()) profile(file) else null
    require(previous==null || previous.getString("target")==target) { "That ID belongs to another target." }
    val integrated=config.optBoolean("integrated")
    val prefix=if(config.optBoolean("direct")) "direct-" else ""
    require(previous==null || previous.optBoolean("integrated")==integrated) { "Use a different package ID for this mode." }
    val version = (previous?.getInt("version") ?: 0)+1
    config.put("version",version)
    val props = Properties()
    props["target"]=target
    props["direct"]=config.optBoolean("direct").toString()
    val settings = config.getJSONObject("options")
    for (name in settings.keys()) props[name]=settings.get(name).toString()
    val work = File.createTempFile("aas","tmp",cacheDir)
    work.delete()
    check(work.mkdir())
    try {
        val raw = File(work,"raw.apk")
        val aligned = File(work,"aligned.apk")
        val result = File(work,"signed.apk")
        var iconFound = false
        ZipOutputStream(raw.outputStream().buffered()).use { zip ->
            if(integrated) {
                val payload=File(work,"payload.apk")
                assets.open(prefix+"integrated.bin").use { input->payload.outputStream().use { input.copyTo(it) } }
                val input=source?:integratedSource(pkg)
                require(input.isFile) { "Original APK missing. Import it again." }
                ZipFile(input).use { original ->
                    ZipFile(payload).use { extra -> mergeApk(original,extra,zip,pkg,title,version,props,png) }
                }
            } else {
                assets.open(prefix+"launcher.bin").use { input ->
                    ZipInputStream(input.buffered()).use { base ->
                        while (true) {
                            val entry=base.nextEntry ?: break
                            val name=entry.name
                            if (entry.isDirectory) continue
                            val bytes=when (name) {
                                "AndroidManifest.xml" -> patch(base.readBytes(),pkg,title,version)
                                ICON_PATH -> { iconFound = true; png }
                                else -> if (config.optBoolean("direct") && name.matches(Regex("classes[0-9]*[.]dex")))
                                    directDex(base.readBytes(),pkg) else base.readBytes()
                            }
                            zip.addBytes(name,bytes,entry.method==ZipEntry.STORED || name=="resources.arsc")
                        }
                    }
                }
                check(iconFound) { "Wrapper icon resource missing." }
            }
            zip.addBytes("assets/profile.properties", ByteArrayOutputStream().apply { props.store(this,null) }.toByteArray())
            zip.addBytes("assets/launcher.json",config.toString().toByteArray())
        }
        ZipAlign.align(raw, aligned, 16384,4)
        ApkSigner.Builder(listOf(SigningKeys().signerFor(pkg))).setInputApk(aligned).setOutputApk(result)
            .setMinSdkVersion(29).setV1SigningEnabled(false).setV2SigningEnabled(true)
            .setV3SigningEnabled(true).setV4SigningEnabled(false).build().sign()
        val info=packageManager.getPackageArchiveInfo(result.path,0)
        check(info?.packageName==pkg) { "Generated package did not pass validation." }
        if(integrated && source!=null) {
            val retained=integratedSource(pkg)
            retained.parentFile!!.mkdirs()
            val next=File(work,"source.apk")
            source.copyTo(next)
            android.system.Os.rename(next.path,retained.path)
        }
        android.system.Os.rename(result.path,file.path)
        return file
    } finally { work.deleteRecursively() }
}
