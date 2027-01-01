import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val repoRoot = rootProject.projectDir.parentFile
val localDir = File(repoRoot, ".local")
val ndkHome = System.getenv("ANDROID_NDK_HOME")
    ?: System.getenv("ANDROID_NDK_ROOT")
    ?: File(System.getenv("ANDROID_HOME") ?: "${System.getProperty("user.home")}/android-sdk", "ndk")
        .listFiles()?.maxByOrNull { it.name }?.absolutePath
    ?: ""

fun localProperty(name: String): String? {
    val file = rootProject.file("local.properties")
    if (!file.isFile) return null
    val props = Properties()
    file.inputStream().use { stream -> props.load(stream) }
    return props.getProperty(name)?.takeIf { value -> value.isNotBlank() }
}

fun signingValue(envName: String, propertyName: String): String? =
    System.getenv(envName)?.takeIf { value -> value.isNotBlank() } ?: localProperty(propertyName)

fun gitCommitCount(): Int {
    return try {
        val process = ProcessBuilder("git", "rev-list", "--count", "HEAD")
            .directory(repoRoot)
            .redirectErrorStream(true)
            .start()
        val text = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor() == 0) text.toInt().coerceAtLeast(1) else 1
    } catch (_: Exception) {
        1
    }
}

val commitCount = gitCommitCount()
val lanternStore = signingValue("LANTERN_STORE_FILE", "lantern.storeFile")
val lanternStorePassword = signingValue("LANTERN_STORE_PASSWORD", "lantern.storePassword")
val lanternKeyAlias = signingValue("LANTERN_KEY_ALIAS", "lantern.keyAlias") ?: "lantern-loom"
val lanternKeyPassword = signingValue("LANTERN_KEY_PASSWORD", "lantern.keyPassword")

android {
    namespace = "app.lanternloom.game"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    flavorDimensions += "bisect"
    productFlavors {
        create("bisectA") {
            dimension = "bisect"
            applicationIdSuffix = ".a"
            versionCode = commitCount * 10 + 1
            versionName = "0.1.$commitCount-A"
        }
        create("bisectB") {
            dimension = "bisect"
            applicationIdSuffix = ".b"
            versionCode = commitCount * 10 + 2
            versionName = "0.1.$commitCount-B"
        }
        create("full") {
            dimension = "bisect"
            versionCode = commitCount * 10 + 3
            versionName = "0.1.$commitCount"
        }
    }

    defaultConfig {
        applicationId = "app.lanternloom.game"
        minSdk = 26
        targetSdk = 35
        versionCode = commitCount * 10 + 3
        versionName = "0.1.$commitCount"
        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DMGBA_ROOT=${File(localDir, "mgba-0.10.5").absolutePath}",
                    "-DMGBA_BUILD=${File(localDir, "mgba-arm64-v8a").absolutePath}",
                    "-DBLIP_LIB=${File(localDir, "blip-arm64-v8a/libblip_buf.so").absolutePath}",
                )
            }
        }
    }

    signingConfigs {
        create("lantern") {
            val store = lanternStore
            if (store.isNullOrBlank() || lanternStorePassword.isNullOrBlank() || lanternKeyPassword.isNullOrBlank()) {
                throw GradleException(
                    "Lantern signing is not configured. Set LANTERN_STORE_FILE, LANTERN_STORE_PASSWORD, " +
                        "LANTERN_KEY_ALIAS, and LANTERN_KEY_PASSWORD, or the matching lantern.* keys in local.properties.",
                )
            }
            storeFile = file(store)
            storePassword = lanternStorePassword
            keyAlias = lanternKeyAlias
            keyPassword = lanternKeyPassword
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("lantern")
        }
        debug {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("lantern")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty(
                "robolectric.dependency.repo.url",
                "https://maven-central.storage-download.googleapis.com/maven2",
            )
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    sourceSets {
        getByName("main") {
            assets.srcDir("src/main/assets")
            jniLibs.srcDir("src/main/jniLibs")
        }
    }
}

tasks.register<Exec>("buildCartridge") {
    workingDir = repoRoot
    commandLine("python3", File(repoRoot, "game/cartridge/build.py").absolutePath)
}

tasks.register<Exec>("prepareNative") {
    workingDir = repoRoot
    environment("ANDROID_NDK_HOME", ndkHome)
    environment("ANDROID_HOME", System.getenv("ANDROID_HOME") ?: "${System.getProperty("user.home")}/android-sdk")
    commandLine("bash", File(repoRoot, "android/tools/prepare_native.sh").absolutePath, "arm64-v8a")
}

tasks.named("preBuild").configure {
    dependsOn("buildCartridge", "prepareNative")
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
