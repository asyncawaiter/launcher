import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

android {
    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        resources.excludes.add("META-INF/DEPENDENCIES")
        resources.excludes.add("META-INF/LICENSE")
        resources.excludes.add("META-INF/LICENSE.txt")
        resources.excludes.add("META-INF/license.txt")
        resources.excludes.add("META-INF/NOTICE")
        resources.excludes.add("META-INF/NOTICE.txt")
        resources.excludes.add("META-INF/notice.txt")
        resources.excludes.add("META-INF/ASL2.0")
        resources.excludes.add("META-INF/LICENSE.md")
        resources.excludes.add("META-INF/NOTICE.md")
    }

    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    signingConfigs {
        val localStoreFile = localProps.getProperty("signing.storeFile")?.let { file(it) }
        if (localStoreFile != null && localStoreFile.exists()) {
            create("local-persistent") {
                storeFile = localStoreFile
                storePassword = localProps.getProperty("signing.storePassword") ?: "android"
                keyAlias = localProps.getProperty("signing.keyAlias") ?: "androiddebugkey"
                keyPassword = localProps.getProperty("signing.keyPassword") ?: "android"
            }
        }
        create("gh-actions") {
            storeFile = file("${System.getenv("RUNNER_TEMP")}/keystore/keystore.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }

    defaultConfig {
        applicationId = "de.mm20.launcher2"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = System.getenv("VERSION_CODE_OVERRIDE")?.toIntOrNull() ?: 2026121148
        versionName = "1.42.1-fold.48"
        signingConfig = signingConfigs.findByName("local-persistent")
            ?: signingConfigs.getByName("debug")
    }

    buildTypes {
        release {
            applicationIdSuffix = ".release"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        create("nightly") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".nightly"
            versionNameSuffix = "-${LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))}-nightly"
            signingConfig = signingConfigs.findByName("gh-actions")

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        flavorDimensions += "variant"
        productFlavors {
            create("default") {
                dimension = "variant"
                fun localString(key: String): String =
                    (localProps.getProperty(key) ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
                buildConfigField("String", "JOTS_SYNC_URL", "\"${localString("jots.syncUrl")}\"")
                buildConfigField("String", "JOTS_SYNC_TOKEN", "\"${localString("jots.syncToken")}\"")
                buildConfigField("String", "JOTS_FIREBASE_PROJECT_ID", "\"${localString("jots.firebaseProjectId")}\"")
                buildConfigField("String", "JOTS_FIREBASE_PROJECT_NUMBER", "\"${localString("jots.firebaseProjectNumber")}\"")
                buildConfigField("String", "JOTS_FIREBASE_APP_ID", "\"${localString("jots.firebaseAppId")}\"")
                buildConfigField("String", "JOTS_FIREBASE_API_KEY", "\"${localString("jots.firebaseApiKey")}\"")
            }
            create("fdroid") {
                dimension = "variant"
                versionNameSuffix = "-fdroid"
                buildConfigField("String", "JOTS_SYNC_URL", "\"\"")
                buildConfigField("String", "JOTS_SYNC_TOKEN", "\"\"")
                buildConfigField("String", "JOTS_FIREBASE_PROJECT_ID", "\"\"")
                buildConfigField("String", "JOTS_FIREBASE_PROJECT_NUMBER", "\"\"")
                buildConfigField("String", "JOTS_FIREBASE_APP_ID", "\"\"")
                buildConfigField("String", "JOTS_FIREBASE_API_KEY", "\"\"")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    lint {
        abortOnError = false
    }
    namespace = "de.mm20.launcher2"
    buildFeatures {
        buildConfig = true
    }
}


dependencies {
    implementation(libs.bundles.kotlin)

    //Android Jetpack
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core)
    implementation(libs.androidx.work)

    implementation(libs.coil.core)
    implementation(libs.coil.svg)

    implementation(libs.koin.android)
    "defaultImplementation"(libs.firebase.messaging)

    implementation(project(":services:accounts"))
    implementation(project(":data:applications"))
    implementation(project(":data:appshortcuts"))
    implementation(project(":core:applock"))
    implementation(project(":services:backup"))
    implementation(project(":services:badges"))
    implementation(project(":core:base"))
    implementation(project(":data:calculator"))
    implementation(project(":data:calendar"))
    implementation(project(":data:contacts"))
    implementation(project(":core:crashreporter"))
    implementation(project(":data:currencies"))
    implementation(project(":data:customattrs"))
    implementation(project(":data:searchable"))
    implementation(project(":data:plugins"))
    implementation(project(":data:themes"))
    implementation(project(":data:i18n"))
    implementation(project(":data:files"))
    implementation(project(":core:i18n"))
    implementation(project(":services:icons"))
    implementation(project(":core:ktx"))
    implementation(project(":services:music"))
    implementation(project(":libs:nextcloud"))
    implementation(project(":data:notifications"))
    implementation(project(":libs:owncloud"))
    implementation(project(":core:permissions"))
    implementation(project(":core:profiles"))
    implementation(project(":core:preferences"))
    implementation(project(":services:search"))
    implementation(project(":services:tags"))
    implementation(project(":data:unitconverter"))
    implementation(project(":app:ui"))
    implementation(project(":data:weather"))
    implementation(project(":data:websites"))
    implementation(project(":data:widgets"))
    implementation(project(":data:wikipedia"))
    implementation(project(":data:database"))
    implementation(project(":data:search-actions"))
    implementation(project(":services:global-actions"))
    implementation(project(":services:widgets"))
    implementation(project(":services:favorites"))
    implementation(project(":data:locations"))
    implementation(project(":services:plugins"))
    implementation(project(":core:devicepose"))
    implementation(project(":services:feed"))

    // Uncomment this if you want annoying notifications in your debug builds
    //debugImplementation(libs.leakcanary)
}
