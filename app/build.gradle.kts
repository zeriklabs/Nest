import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    id("kotlin-kapt") // Necesario para que Glide funcione bien
}

fun loadPropertiesFile(fileName: String): Properties = Properties().apply {
    val file = rootProject.file(fileName)
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val keystoreProps = loadPropertiesFile("keystore.properties")
val secretsProps = loadPropertiesFile("secrets.properties")
val localProps = loadPropertiesFile("local.properties")

fun resolveSecret(key: String, fallbackKey: String? = null): String {
    return secretsProps.getProperty(key)
        ?: localProps.getProperty(key)
        ?: System.getenv(key)
        ?: fallbackKey?.let {
            secretsProps.getProperty(it) ?: localProps.getProperty(it) ?: System.getenv(it)
        }
        ?: ""
}

val releaseStoreFilePath = keystoreProps.getProperty("storeFile")
    ?: localProps.getProperty("RELEASE_STORE_FILE")
    ?: System.getenv("KEYSTORE_FILE")
val releaseStorePassword = keystoreProps.getProperty("storePassword")
    ?: localProps.getProperty("RELEASE_STORE_PASSWORD")
    ?: System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias = keystoreProps.getProperty("keyAlias")
    ?: localProps.getProperty("RELEASE_KEY_ALIAS")
    ?: System.getenv("KEY_ALIAS")
val releaseKeyPassword = keystoreProps.getProperty("keyPassword")
    ?: localProps.getProperty("RELEASE_KEY_PASSWORD")
    ?: System.getenv("KEY_PASSWORD")

val hasReleaseSigning = !releaseStoreFilePath.isNullOrBlank()
    && !releaseStorePassword.isNullOrBlank()
    && !releaseKeyAlias.isNullOrBlank()
    && !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.pixelfox.agenda"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.pixelfox.agenda"
        minSdk = 26
        targetSdk = 37
        versionCode = 67
        versionName = "1.5.2 (Albatros)"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "NOTIFICATION_SERVER_URL",
            resolveSecret("NOTIFICATION_SERVER_URL").asBuildConfigString()
        )
        buildConfigField(
            "String",
            "ADMIN_EMAIL",
            resolveSecret("ADMIN_EMAIL").asBuildConfigString()
        )
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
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
        buildConfig = true
        viewBinding = true
        compose = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.activity)
    implementation(libs.core.ktx)
    
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.android.installreferrer:installreferrer:2.2")

    implementation("androidx.navigation:navigation-fragment-ktx:2.8.3")
    implementation("androidx.navigation:navigation-ui-ktx:2.8.3")
    implementation("androidx.biometric:biometric:1.1.0")

    implementation(platform("com.google.firebase:firebase-bom:33.5.1"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.android.gms:play-services-auth:21.2.0")

    // In-app updates
    implementation(libs.play.app.update)
    implementation(libs.play.app.update.ktx)
    implementation(libs.taptargetview)

    implementation("com.android.volley:volley:1.2.1")

    // Glide con compilador activado
    implementation("com.github.bumptech.glide:glide:4.16.0")
    kapt("com.github.bumptech.glide:compiler:4.16.0")

    implementation(libs.glance.appwidget)

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
