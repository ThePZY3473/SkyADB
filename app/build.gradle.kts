plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.CutePZY.SkyADB"
    compileSdk = 37
    val ciVersionCode = providers.environmentVariable("VERSION_CODE").map { it.toInt() }.orNull
    val ciVersionName = providers.environmentVariable("VERSION_NAME").orNull
    val signingStoreFile = providers.environmentVariable("SIGNING_STORE_FILE").orNull
    val keyAliasValue = providers.environmentVariable("KEY_ALIAS").orNull
    val keyStorePasswordValue = providers.environmentVariable("KEY_STORE_PASSWORD").orNull
    val keyPasswordValue = providers.environmentVariable("KEY_PASSWORD").orNull
    val releaseSigningEnabled = !signingStoreFile.isNullOrBlank() &&
        !keyAliasValue.isNullOrBlank() &&
        !keyStorePasswordValue.isNullOrBlank() &&
        !keyPasswordValue.isNullOrBlank()

    defaultConfig {
        applicationId = "com.CutePZY.SkyADB"
        minSdk = 24
        targetSdk = 37
        versionCode = ciVersionCode ?: 1000
        versionName = ciVersionName ?: "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (releaseSigningEnabled) {
                storeFile = file(signingStoreFile!!)
                storeType = "JKS"
                keyAlias = keyAliasValue!!
                storePassword = keyStorePasswordValue!!
                keyPassword = keyPasswordValue!!
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // 环境变量提供完整的发布签名密钥时（例如 CI），Debug 构建也使用该签名，
            // 使构建校验产出的 APK 可以覆盖安装到已发布的正式版上。
            if (releaseSigningEnabled) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseSigningEnabled) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            // Bouncy Castle 的 Java 多版本 OSGi 描述不是 Android 运行时资源。
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            merges += "META-INF/LICENSE.md"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

// 目标设备应用名称/图标探针：编译 Java 并用 SDK 自带 d8 转为 dex，作为 assets 打入 APK。
val probeClasses = layout.buildDirectory.dir("probe/classes")
val probeAssets = layout.buildDirectory.dir("generated/probeAssets")
val compileAppProbe = tasks.register<JavaCompile>("compileAppProbe") {
    source = fileTree("src/probe/java") { include("*.java") }
    classpath = files(androidComponents.sdkComponents.bootClasspath)
    destinationDirectory = probeClasses
    sourceCompatibility = "8"
    targetCompatibility = "8"
    options.encoding = "UTF-8"
}
val probeD8Jar = androidComponents.sdkComponents.sdkDirectory.map {
    it.file("build-tools/${android.buildToolsVersion}/lib/d8.jar")
}
val dexAppProbe = tasks.register<JavaExec>("dexAppProbe") {
    dependsOn(compileAppProbe)
    val output = probeAssets.map { it.dir("probe") }
    inputs.dir(probeClasses)
    outputs.dir(output)
    classpath = files(probeD8Jar)
    mainClass = "com.android.tools.r8.D8"
    doFirst {
        output.get().asFile.mkdirs()
        args = listOf(
            "--min-api", "21",
            "--output", output.get().asFile.absolutePath,
            probeClasses.get().file("SkyAppsProbe.class").asFile.absolutePath,
        )
    }
}
android.sourceSets.getByName("main").assets.directories.add(probeAssets.get().asFile.absolutePath)
tasks.named("preBuild").configure { dependsOn(dexAppProbe) }

dependencies {
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.nav)
    implementation(libs.koog.openai)
    implementation(libs.koog.ktor)
    implementation(libs.koog.mcp) {
        // 排除与当前 kotlinx-serialization 版本不匹配且 Android 未使用的后端。
        exclude(group = "ai.koog", module = "prompt-executor-llms-all")
        exclude(group = "ai.koog", module = "prompt-executor-llms-all-android")
        exclude(group = "ai.koog", module = "serialization-jackson")
    }
    implementation(libs.ktor.okhttp)
    implementation(libs.enriched.markdown)
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    // 二维码扫码配对连接
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kadb)
    implementation(libs.kadb.mdns)
    implementation(project(":fastboot"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.okio)
    implementation(libs.timber)

    testImplementation(libs.junit)
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
