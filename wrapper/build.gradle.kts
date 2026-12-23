plugins { id("com.android.application") }
android {
    namespace = "com.mag.anyauto"
    compileSdk = 36
    defaultConfig { minSdk = 29; targetSdk = 35; versionCode = 17; versionName = "0.17" }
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

// All direct dependency paths use stdlib 1.8+, which includes both JDK extensions.
configurations.matching { it.name.startsWith("direct") }.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
}
