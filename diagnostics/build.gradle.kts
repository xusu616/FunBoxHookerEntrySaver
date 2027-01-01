plugins {
    id("com.android.application") version "8.12.1"
    id("org.jetbrains.kotlin.android") version "2.2.10"
}

val vectorHookBridge = providers.gradleProperty("vectorHookBridge").orElse("").get()
require(vectorHookBridge.isEmpty() || vectorHookBridge.matches(Regex("[A-Za-z_][A-Za-z0-9_.]*")))

android {
    namespace = "dev.funbox.entryprobe"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.funbox.entryprobe"
        minSdk = 29
        targetSdk = 35
        versionCode = 10
        versionName = "1.9"
        buildConfigField("String", "VECTOR_HOOK_BRIDGE", "\"$vectorHookBridge\"")
    }

    buildFeatures { buildConfig = true }
    sourceSets["main"].java.srcDir("../shared/src/main/kotlin")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly("de.robv.android.xposed:api:82")
}
