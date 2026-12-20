import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val bindingFile = rootProject.file("../bridge/data/device_binding.json")
@Suppress("UNCHECKED_CAST")
val bindingConfig: Map<String, Any?> = if (bindingFile.exists()) {
    (JsonSlurper().parse(bindingFile) as? Map<String, Any?>) ?: emptyMap()
} else {
    emptyMap()
}

fun bindingStr(key: String, fallback: String = ""): String =
    (bindingConfig[key]?.toString() ?: fallback)
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

fun bindingInt(key: String, fallback: Int): Int =
    (bindingConfig[key] as? Number)?.toInt() ?: fallback

val boundPort = bindingInt("port", 8787)
val boundDiscoveryPort = bindingInt("discoveryPort", 8788)
val boundHostName = bindingStr("pcHostname", "")
val boundBindingId = bindingStr("bindingId", "")
val boundDeviceName = bindingStr("deviceName", "")
val boundToken = bindingStr("token", "")
val boundLanIp = bindingStr("lanIp", "")
val boundTailscaleIp = bindingStr("tailscaleIp", "")
val boundTailscaleHost = bindingStr("tailscaleHost", "")

val boundLanUrl = if (boundLanIp.isNotBlank()) "http://$boundLanIp:$boundPort" else ""
val boundTailscaleUrl = if (boundTailscaleIp.isNotBlank()) "http://$boundTailscaleIp:$boundPort" else ""
val boundMagicDnsUrl = if (boundTailscaleHost.isNotBlank()) "http://$boundTailscaleHost:$boundPort" else ""
val boundUsbUrl = "http://127.0.0.1:$boundPort"

android {
    namespace = "com.bfailab.antigravity"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.bfailab.antigravity"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "BOUND_HOST_NAME", "\"$boundHostName\"")
        buildConfigField("String", "BOUND_BINDING_ID", "\"$boundBindingId\"")
        buildConfigField("String", "BOUND_DEVICE_NAME", "\"$boundDeviceName\"")
        buildConfigField("String", "BOUND_BRIDGE_TOKEN", "\"$boundToken\"")
        buildConfigField("String", "BOUND_LAN_URL", "\"$boundLanUrl\"")
        buildConfigField("String", "BOUND_TAILSCALE_URL", "\"$boundTailscaleUrl\"")
        buildConfigField("String", "BOUND_MAGIC_DNS_URL", "\"$boundMagicDnsUrl\"")
        buildConfigField("String", "BOUND_USB_URL", "\"$boundUsbUrl\"")
        buildConfigField("int", "BOUND_BRIDGE_PORT", boundPort.toString())
        buildConfigField("int", "BOUND_DISCOVERY_PORT", boundDiscoveryPort.toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.activity:activity-compose:1.10.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
