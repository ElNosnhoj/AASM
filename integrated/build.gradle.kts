import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.ScopedArtifacts
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.JarEntry

plugins { id("com.android.application") }
android {
    namespace = "com.mag.anyauto"
    compileSdk = 36
    defaultConfig { minSdk = 29; targetSdk = 35; versionCode = 17; versionName = "0.17" }
    sourceSets["main"].apply {
        manifest.srcFile("../wrapper/src/main/AndroidManifest.xml")
        java.srcDir("../wrapper/src/main/java")
        aidl.srcDir("../wrapper/src/main/aidl")
        res.srcDir("../wrapper/src/main/res")
    }
    // Keep the target's 0x7f resources intact.
    androidResources.additionalParameters += listOf("--package-id","0x80")
    buildFeatures { aidl = true }
    if (rootProject.file("local-sdk/aauto.aar").isFile) {
        buildTypes.create("direct") { initWith(buildTypes.getByName("release")) }
        sourceSets["direct"].setRoot(rootProject.file("wrapper/src/direct").absolutePath)
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    val sdk = rootProject.file("local-sdk/aauto.aar")
    if (sdk.isFile) {
        add("directImplementation", files(sdk))
        add("directImplementation", "androidx.fragment:fragment:1.5.4")
    }
    implementation("androidx.car.app:app:1.7.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}

// The target DEX files can contain an R8-trimmed copy of IconCompat or DefaultLifecycleObserver. Give the
// integrated library its own class identity before D8, including CarApp's callers.
// Keep the public Car App protocol, resource IDs and the target APK untouched.
abstract class IsolateCarDependencies : DefaultTask() {
    @get:Classpath abstract val jars: ListProperty<RegularFile>
    @get:Classpath abstract val directories: ListProperty<Directory>
    @get:OutputFile abstract val output: RegularFileProperty

    @TaskAction fun isolate() {
        val original="androidx/core/graphics/drawable/IconCompat"
        val replacement="androidx/core/graphics/drawable/AasmIconCompat"
        // Keep the target's optimized collection classes separate from the ones
        // instantiated by FragmentFactory and other integrated callers.
        val collection="androidx/collection/"
        val privateCollection="dev/aas/internal/collection/"
        val remapper=object : Remapper() {
            override fun map(internalName:String):String =
                if (internalName.startsWith(collection)) privateCollection+internalName.removePrefix(collection)
                else if(internalName.startsWith(original)) replacement+internalName.removePrefix(original)
                else if (internalName.startsWith("androidx/lifecycle/DefaultLifecycleObserver"))
                    internalName.replaceFirst("DefaultLifecycleObserver","AasmDefaultLifecycleObserver")
                else internalName
        }
        val seen=mutableSetOf<String>()
        JarOutputStream(output.get().asFile.outputStream().buffered()).use { out ->
            fun writeClass(bytes:ByteArray) {
                val reader=ClassReader(bytes)
                val name=remapper.map(reader.className)
                require(seen.add(name)) { "Duplicate class in integrated payload: $name" }
                val writer=ClassWriter(0)
                reader.accept(ClassRemapper(writer,remapper),0)
                out.putNextEntry(JarEntry("$name.class").apply { time=0 })
                out.write(writer.toByteArray())
                out.closeEntry()
            }
            for (file in jars.get()) JarFile(file.asFile).use { jar ->
                for (entry in jar.entries()) {
                    if (entry.name.endsWith(".class") && !entry.name.startsWith("META-INF/"))
                        jar.getInputStream(entry).use { writeClass(it.readBytes()) }
                }
            }
            for (dir in directories.get()) dir.asFile.walkTopDown()
                .filter { it.isFile && it.extension=="class" }.forEach { writeClass(it.readBytes()) }
        }
        check(replacement in seen && original !in seen)
        check(seen.none { it.startsWith(collection) })
        if ("androidx/fragment/app/FragmentFactory" in seen)
            check(privateCollection+"SimpleArrayMap" in seen)
    }
}

androidComponents.onVariants { variant ->
    if (variant.buildType !in setOf("release","direct")) return@onVariants
    val task=tasks.register<IsolateCarDependencies>("isolateCarDependencies" + variant.name)
    variant.artifacts.forScope(ScopedArtifacts.Scope.ALL).use(task).toTransform(
        ScopedArtifact.CLASSES, IsolateCarDependencies::jars, IsolateCarDependencies::directories, IsolateCarDependencies::output)
}

// All direct dependency paths use stdlib 1.8+, which includes both JDK extensions.
configurations.matching { it.name.startsWith("direct") }.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
}
