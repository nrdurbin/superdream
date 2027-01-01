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

android {
    namespace = "app.lanternloom.game"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "app.lanternloom.game"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-spike"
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

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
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
}
