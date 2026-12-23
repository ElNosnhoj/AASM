plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val embed by tasks.registering(Sync::class) {
    if (rootProject.file("local-sdk/aauto.aar").isFile) {
        dependsOn(":wrapper:assembleDirect", ":integrated:assembleDirect")
        from(project(":wrapper").layout.buildDirectory.dir("outputs/apk/direct")) { include("*.apk"); rename { "direct-launcher.bin" } }
        from(project(":integrated").layout.buildDirectory.dir("outputs/apk/direct")) { include("*.apk"); rename { "direct-integrated.bin" } }
    }
    dependsOn(":wrapper:assembleRelease", ":integrated:assembleRelease")
    from(project(":integrated").layout.buildDirectory.dir("outputs/apk/release")) { include("*.apk"); rename { "integrated.bin" } }
    from(project(":wrapper").layout.buildDirectory.dir("outputs/apk/release")) { include("*.apk"); rename { "launcher.bin" } }
    into(layout.buildDirectory.dir("embedded"))
}
android {
    namespace = "dev.aas.patcher"
    compileSdk = 36
    defaultConfig { minSdk = 29; targetSdk = 35; versionCode = 30; versionName = "0.30" }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("embedded"))
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation("io.github.reandroid:ARSCLib:1.3.8")
    implementation("com.android.tools.build:apksig:8.7.3")
    implementation("androidx.core:core-ktx:1.15.0")
}

tasks.named("preBuild") { dependsOn(embed) }
