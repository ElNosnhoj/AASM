package dev.aas.patcher

import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlElement
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.util.Properties

// CarAppApiLevels reads this root Java resource during the host's GET_APP_VERSION call.
private const val CAR_LEVEL="car-app-api.level"
private const val CAR_LIBRARY="META-INF/androidx.car.app_app.version"
private const val AAS_PREFIX="res/aasm/"
internal const val INTEGRATED_ICON="assets/aasm/icon.png"
private fun ZipFile.data(name:String)=getInputStream(requireNotNull(getEntry(name)) {
    "Missing $name. Use a complete, single APK."
}).use { it.readBytes() }

private fun ResXmlElement.attr(key:String)=searchAttributeByName(key)?.valueAsString
private fun ResXmlElement.children()=getElements().asSequence().filterIsInstance<ResXmlElement>().toList()

// Keep the source Application and components intact. Only the launcher entry is redirected.
private fun combinedManifest(source:ZipFile,template:ZipFile,pkg:String,title:String,version:Int,
                             props:Properties):ByteArray {
    val doc=AndroidManifestBlock.load(source.data("AndroidManifest.xml").inputStream())
    val original=doc.packageName
    require(original==props["target"] && original!=BASE && doc.manifestElement.searchAttributeByName("split")==null) {
        "Expected a single, unmodified target APK."
    }
    doc.ensureFullClassNames()
    val app=requireNotNull(doc.applicationElement)
    require(doc.manifestElement.searchAttributeByName("sharedUserId")==null &&
            doc.manifestElement.children().none { it.name=="uses-split" } &&
            app.attr("isSplitRequired")!="true" &&
            app.children().none { it.attr("name")=="com.android.vending.splits.required" && it.attr("value")=="true" }) {
        "Split APKs and shared-UID apps are not supported."
    }
    if ((doc.minSdkVersion ?: 1)<29) doc.setMinSdkVersion(29)
    val launcher=app.children().filter { it.name=="activity" || it.name=="activity-alias" }.filter {
        it.children().any { f-> f.name=="intent-filter" && f.children().any { c->
            c.name=="category" && c.attr("name")=="android.intent.category.LAUNCHER" } }
    }
    val first=launcher.firstOrNull { it.attr("enabled")!="false" }
    require(first!=null) { "The target has no usable launcher." }
    props["embedded_component"]=requireNotNull(first.attr("name"))
    for(activity in launcher) {
        activity.removeElementsIf { item->
            val el=item as? ResXmlElement
            el?.name=="intent-filter" && el.children().any {
                it.name=="category" && it.attr("name")=="android.intent.category.LAUNCHER"
            }
        }
    }
    require(app.children().none { it.attr("name") in listOf("com.google.android.gms.car.application",
            "rikka.shizuku.ShizukuProvider","$BASE.MainActivity","$BASE.RuntimeProvider") }) {
        "This APK already contains car or Shizuku components."
    }
    renameComponents(doc,original,pkg)
    doc.setPackageName(pkg)
    doc.setVersionCode(version)
    doc.setApplicationLabel(title)
    val extra=AndroidManifestBlock.load(patch(template.data("AndroidManifest.xml"),pkg,title,version).inputStream())
    doc.setIconResourceId(extra.iconResourceId)
    doc.setRoundIconResourceId(extra.iconResourceId)
    for(p in extra.usesPermissions) if(doc.getUsesPermission(p)==null) doc.addUsesPermission(p)
    val queries=doc.manifestElement.getElement("queries")?:doc.manifestElement.newElement("queries")
    for(node in extra.manifestElement.children().filter { it.name=="queries" }.flatMap { it.children() })
        queries.newElement(node.name).merge(node)
    val names=setOf("$BASE.MainActivity","$BASE.PreviewActivity","$BASE.HelpActivity",
        "$BASE.car.AnyAutoService",directName(pkg),"$BASE.RuntimeProvider","rikka.shizuku.ShizukuProvider",
        "com.google.android.gms.car.application","androidx.car.app.minCarApiLevel","moe.shizuku.client.V3_SUPPORT")
    for(node in extra.applicationElement.children().filter { it.attr("name") in names }) {
        val copy=app.newElement(node.name)
        copy.merge(node)
        if(node.name=="service") copy.removeAttributesWithName("icon")
    }
    val carService=if(props.getProperty("direct")=="true") directName(pkg) else "$BASE.car.AnyAutoService"
    require(app.children().any { it.attr("name")==carService }) { "Missing AAS car service." }
    doc.refresh()
    return doc.bytes
}

private fun combinedResources(source:ZipFile,template:ZipFile,pkg:String,original:String):ByteArray {
    val target=TableBlock.load(source.data("resources.arsc").inputStream())
    val aas=TableBlock.load(template.data("resources.arsc").inputStream())
    require(target.packages.asSequence().none { it.id==128 } && aas.packages.asSequence().any { it.id==128 }) {
        "Unsupported resource package IDs."
    }
    // Morphe resolves branding IDs by the running package name. Keep numeric
    // IDs and unrelated targets intact, including their resource namespaces.
    for (block in target.packages) {
        if (block.id == 127 && block.name == original && block.getResource("id","morphe_check_icon") != null) {
            require(pkg.length < 128) { "Use a wrapper ID under 128 characters for Morphe resources." }
            block.setName(pkg)
        }
    }
    for(item in aas.tableStringPool.iterator()) {
        val path=item.get() ?: continue
        if(path.startsWith("res/")) item.set(AAS_PREFIX+path.removePrefix("res/"))
    }
    aas.refresh()
    target.merge(aas)
    target.refresh()
    return target.bytes
}

internal fun mergeApk(source:ZipFile,template:ZipFile,out:ZipOutputStream,pkg:String,title:String,
                      version:Int,props:Properties,png:ByteArray) {
    val dex=Regex("classes([0-9]+)?[.]dex")
    var last=0
    fun include(z:ZipFile,entry:ZipEntry,path:String) {
        require(path.split('/').none {it==".." || it.isEmpty()} && !path.contains('\\')) { "Invalid APK path" }
        val copy=ZipEntry(path)
        if(entry.method==ZipEntry.STORED) {
            copy.method=ZipEntry.STORED
            copy.size=entry.size
            copy.compressedSize=entry.size
            copy.crc=entry.crc
        }
        out.putNextEntry(copy)
        z.getInputStream(entry).use { it.copyTo(out) }
        out.closeEntry()
    }
    require(source.getEntry("classes.dex")!=null && source.getEntry("assets/launcher.json")==null &&
        source.getEntry("assets/profile.properties")==null && source.getEntry("assets/aasm/icon.png")==null) {
        "Choose an original APK with its own code."
    }
    require(template.getEntry(ICON_PATH)!=null) { "Integrated template icon missing." }
    val level=template.data(CAR_LEVEL)
    require((level.toString(Charsets.UTF_8).trim().toIntOrNull() ?: 0)>0) { "Invalid Android Auto API level in template." }
    out.addBytes(CAR_LEVEL,level)
    out.addBytes(CAR_LIBRARY,template.data(CAR_LIBRARY))
    val manifest=combinedManifest(source,template,pkg,title,version,props)
    val resources=combinedResources(source,template,pkg,props.getProperty("target"))
    for(e in source.entries()) {
        val n=e.name
        if(e.isDirectory || n==CAR_LEVEL || n==CAR_LIBRARY || n=="AndroidManifest.xml" || n=="resources.arsc" ||
            n.startsWith("META-INF/") && n.substringAfterLast('.').uppercase() in setOf("SF","RSA","DSA","EC","MF") ||
            n.startsWith("assets/dexopt/")) continue
        require(!n.startsWith(AAS_PREFIX)) { "Reserved AASM resource path" }
        dex.matchEntire(n)?.let { last=maxOf(last,it.groupValues[1].toIntOrNull()?:1) }
        include(source,e,n)
    }
    for(e in template.entries()) {
        if(e.isDirectory) continue
        when {
            dex.matches(e.name) -> {
                last++
                if (props.getProperty("direct")=="true")
                    out.addBytes("classes$last.dex",directDex(template.data(e.name),pkg),e.method==ZipEntry.STORED)
                else include(template,e,"classes$last.dex")
            }
            e.name.startsWith("res/") -> {
                val path=AAS_PREFIX+e.name.removePrefix("res/")
                if(e.name==ICON_PATH) out.addBytes(path,png) else include(template,e,path)
            }
        }
    }
    out.addBytes(INTEGRATED_ICON,png)
    out.addBytes("AndroidManifest.xml",manifest)
    out.addBytes("resources.arsc",resources,true)
}
