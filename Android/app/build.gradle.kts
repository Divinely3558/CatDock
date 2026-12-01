plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

import java.util.Properties

// 签名凭据来自 gitignore 的 Android/keystore.properties（storeFile/storePassword/keyAlias/keyPassword）。
// 文件缺失时 release 仍可构建为 unsigned，不破坏 CI 与源码阅读。
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

// ====== 版本号：唯一来源 Android/VERSION（单行 PEP440，如 1.2.5 / 1.2.6a0 / 1.2.6.post0）======
// versionName 直接取文件原文；versionCode 由 X.Y.Z 与后缀推导，保证 a < b < rc < 正式 < post 且单调递增。
// 格式不合规时直接构建失败，避免版本号漂移。
val versionFile = rootProject.file("VERSION")
val appVersion = if (versionFile.isFile) versionFile.readText().trim() else ""
val versionMatch = Regex("""^(\d+)\.(\d+)\.(\d+)(?:(a|b|rc)(\d+))?(?:\.post(\d+))?$""")
    .matchEntire(appVersion)
    ?: throw GradleException(
        "Android/VERSION 内容不合法（需符合 PEP440：X.Y.Z[{a|b|rc}N][.postN]），当前值：\"$appVersion\""
    )
val vMajor = versionMatch.groupValues[1].toInt()
val vMinor = versionMatch.groupValues[2].toInt()
val vPatch = versionMatch.groupValues[3].toInt()
val vPreKind = versionMatch.groupValues[4]
val vPreNum = versionMatch.groupValues[5].ifEmpty { "0" }.toInt()
val vPostNum = versionMatch.groupValues[6]
if (vPreKind.isNotEmpty() && vPostNum.isNotEmpty()) {
    throw GradleException("Android/VERSION 不支持同时带预发布与 post 后缀：\"$appVersion\"")
}
if (vMajor > 209 || vMinor > 99 || vPatch > 99 || vPreNum > 99 || (vPostNum.toIntOrNull() ?: 0) > 99) {
    throw GradleException("Android/VERSION 超出约束（X ≤ 209，Y/Z/N ≤ 99）：\"$appVersion\"")
}
val vTier = when {
    vPreKind == "a" -> 100 + vPreNum
    vPreKind == "b" -> 200 + vPreNum
    vPreKind == "rc" -> 300 + vPreNum
    vPostNum.isNotEmpty() -> 500 + vPostNum.toInt()
    else -> 400
}
val appVersionCode = (vMajor * 10000 + vMinor * 100 + vPatch) * 1000 + vTier

android {
    namespace = "com.catdock.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.catdock.app"
        minSdk = 24
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        create("release") {
            val storeFilePath = keystoreProps.getProperty("storeFile")
            if (storeFilePath != null) {
                storeFile = rootProject.file(storeFilePath)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    // Compose BOM 统一管理 UI 依赖版本
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)

    // 会话持久化
    implementation(libs.androidx.datastore.preferences)

    // 网络层：Retrofit + OkHttp + kotlinx-serialization
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    // m3u8 预览播放（Media3 ExoPlayer HLS）
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
