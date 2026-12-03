import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// google-services.json est gitignored (écrit depuis un secret en CI) : sans
// lui, le build passe quand même, simplement sans push FCM.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

// versionName = contenu du fichier VERSION (racine). versionCode calculé
// depuis versionName (majeur × 1 000 000 + mineur × 1 000 + patch, suffixe
// « -xxx » ignoré) : toujours croissant d'une release à l'autre et au-dessus
// des codes de l'ancienne appli Capacitor (même schéma).
val appVersionName: String = providers
    .fileContents(rootProject.layout.projectDirectory.file("VERSION"))
    .asText
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .getOrElse("0.0.0-dev")

val appVersionCode: Int = run {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)(-.*)?$""").matchEntire(appVersionName)
        ?: throw GradleException("VERSION invalide : « $appVersionName » (attendu X.Y.Z)")
    val (major, minor, patch) = match.destructured.toList().take(3).map { it.toInt() }
    if (minor >= 1000 || patch >= 1000) {
        throw GradleException("VERSION $appVersionName : mineur et patch doivent rester sous 1000 (versionCode)")
    }
    major * 1_000_000 + minor * 1_000 + patch
}

// Signature release seulement si les 4 variables sont fournies (CI).
val keystoreFile = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
val keystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val keyAliasName = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val keyPasswordValue = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning = listOf(keystoreFile, keystorePassword, keyAliasName, keyPasswordValue)
    .all { !it.isNullOrBlank() }

android {
    namespace = "io.karelisio.orbit"
    // compileSdk 37.2 : exigé par Compose 1.13 / material3 1.5 (API Expressive).
    // targetSdk reste 36 (comportement runtime).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.karelisio.orbit"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "API_URL", "\"https://orbit-api.karelisio.workers.dev\"")
        buildConfigField("String", "WENN_API_URL", "\"https://wenn-api.karelisio.workers.dev\"")
        buildConfigField("String", "GITHUB_REPO", "\"Karelisio/Orbit\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystoreFile!!)
                storePassword = keystorePassword
                keyAlias = keyAliasName
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    testOptions {
        // Robolectric : ressources, manifeste et thèmes de l'appli dans les tests JVM.
        unitTests { isIncludeAndroidResources = true }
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

room {
    schemaDirectory("$projectDir/schemas")
}

// Fuseau des tests JVM : Europe/Paris par défaut, -PtestTz=… pour un autre
// (la CI repasse les tests en America/Montreal).
tasks.withType<Test>().configureEach {
    systemProperty("user.timezone", providers.gradleProperty("testTz").getOrElse("Europe/Paris"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.material.kolor)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
