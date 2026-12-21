import com.android.build.api.variant.FilterConfiguration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val searchUrl: String = providers.gradleProperty("gara.searchUrl").get()
val kobboIssuer: String = providers.gradleProperty("gara.kobboIssuer").get()
val kobboClientId: String = providers.gradleProperty("gara.kobboClientId").get()

// Versão: a tag do lançamento define o nome (v0.6.0 → 0.6.0) e o número da execução, o código.
val garaVersionName: String = providers.gradleProperty("gara.versionName").getOrElse("0.6.0")
val garaVersionCode: Int = providers.gradleProperty("gara.versionCode").map { it.toInt() }.getOrElse(1)

// Um APK por processador só quando pedido (lançamentos); o APK de debug continua único.
val splitByAbi: Boolean = providers.gradleProperty("gara.splitAbi").map { it.toBoolean() }.getOrElse(false)

// Chave de assinatura dos lançamentos, vinda de variáveis de ambiente (segredos do GitHub).
val releaseKeystore: String? = providers.environmentVariable("GARA_KEYSTORE").orNull

android {
    namespace = "br.com.kobbo.gara"
    // O GeckoView 162 exige compilar com a API 37.2.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "br.com.kobbo.gara"
        minSdk = 26
        targetSdk = 37
        versionCode = garaVersionCode
        versionName = garaVersionName

        buildConfigField("String", "SEARCH_URL", "\"$searchUrl\"")
        buildConfigField("String", "KOBBO_ISSUER", "\"$kobboIssuer\"")
        buildConfigField("String", "KOBBO_CLIENT_ID", "\"$kobboClientId\"")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("GARA_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("GARA_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("GARA_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sem a chave (builds de teste), assina com a chave de debug para poder instalar.
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    splits {
        abi {
            isEnable = splitByAbi
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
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
}

// Cada APK por processador ganha um código de versão próprio, para a instalação certa vencer.
val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86_64" to 3)
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
            val code = abiCodes[abi]
            if (code != null) output.versionCode.set(garaVersionCode * 10 + code)
        }
    }
}

dependencies {
    implementation(libs.geckoview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.swiperefreshlayout)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
