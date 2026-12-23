package dev.aas.patcher

import android.content.pm.PackageManager
import android.content.pm.PackageInfo
import android.os.Build

internal data class Status(
    val wrapper:String, val installed:Boolean, val missing:Boolean, val target:String, val hasTarget:Boolean,
    val permission:String, val allowed:Boolean, val source:String, val play:Boolean, val canRequest:Boolean
)

private const val PLAY="com.android.vending"
private const val SHIZUKU="moe.shizuku.manager.permission.API_V23"

@Suppress("DEPRECATION")
internal fun readStatus(pm:PackageManager,pkg:String,target:String,version:Int):Status {
    fun info(id:String):PackageInfo? = runCatching { pm.getPackageInfo(id,0) }.getOrNull()
    fun source(id:String):String? = runCatching {
        if(Build.VERSION.SDK_INT>=30) pm.getInstallSourceInfo(id).installingPackageName
        else pm.getInstallerPackageName(id)
    }.getOrNull()
    var missing=false
    val app=try {
        pm.getPackageInfo(pkg,0)
    } catch (_:PackageManager.NameNotFoundException) {
        missing=true
        null
    } catch (_:RuntimeException) { null }
    val installed=app!=null
    val wrapper=when {
        app==null && !missing -> "Wrapper status unavailable"
        app==null -> "Wrapper · Not installed"
        app.longVersionCode<version -> "Wrapper · Installed v${app.longVersionCode} · Update ready"
        else -> "Wrapper · Installed v${app.longVersionCode}"
    }
    val hasTarget=info(target)!=null
    val targetText=if(!hasTarget) "Target · Not found" else
        "Target · Installed · "+when(val name=source(target)){
            PLAY -> "Google Play"
            null -> "Source unknown"
            else -> name
        }
    val allowed=installed && runCatching {
        pm.checkPermission(SHIZUKU,pkg)==PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
    val available=installed && runCatching { pm.getPermissionInfo(SHIZUKU,0) }.isSuccess
    val permission=when {
        !installed -> "Shizuku · Install wrapper first"
        allowed -> "Shizuku · Allowed"
        !available -> "Shizuku · Permission unavailable"
        else -> "Shizuku · No saved grant"
    }
    val installer=if(installed) source(pkg) else null
    val car=when {
        !installed -> "Install wrapper first"
        installer==PLAY -> "Google Play"
        installer==null -> "Unknown"
        else -> installer
    }
    return Status(wrapper,installed,missing,targetText,hasTarget,permission,allowed,
        "Car install source · "+car,installer==PLAY,available && !allowed)
}
