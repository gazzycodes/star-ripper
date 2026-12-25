plugins {
    id("com.android.application")
    kotlin("android")
}
val gdx = property("gdxVersion")
val natives: Configuration by configurations.creating
val build = file("BUILD").readText().trim().toInt()      // raise by one for every APK handed out

android {
    namespace = "com.uruj.starripper"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.uruj.starripper"
        minSdk = 26
        targetSdk = 35      // 36 stops sending the Back key; move once the game listens the new way
        versionCode = build
        versionName = "0.1.$build"
        buildConfigField("boolean", "FLIGHT_LOG", (property("flightLog") == "on").toString())
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    buildFeatures { buildConfig = true }
    sourceSets["main"].assets.srcDir(rootProject.file("assets"))
    // The key never lives in the repository: the build reads it from the environment, and without it the APK is simply unsigned.
    val keyFile = System.getenv("SIGN_KEYSTORE")
    signingConfigs {
        if (keyFile != null) create("lasting") {
            storeFile = file(keyFile)
            storePassword = System.getenv("SIGN_STORE_PASSWORD")
            keyAlias = System.getenv("SIGN_KEY_ALIAS")
            keyPassword = System.getenv("SIGN_STORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("lasting")
        }
        debug { applicationIdSuffix = ".debug" }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { checkReleaseBuilds = false; abortOnError = false }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-android:$gdx")
    for (abi in listOf("arm64-v8a", "armeabi-v7a", "x86_64")) {
        natives("com.badlogicgames.gdx:gdx-platform:$gdx:natives-$abi")
        natives("com.badlogicgames.gdx:gdx-freetype-platform:$gdx:natives-$abi")
    }
}

val unpackNatives by tasks.registering {
    val from = natives; val into = layout.buildDirectory.dir("natives")
    inputs.files(from); outputs.dir(into)
    doLast {
        from.files.forEach { jar ->
            val abi = jar.nameWithoutExtension.substringAfterLast("natives-")
            val dir = into.get().dir(abi)
            project.copy { from(project.zipTree(jar)); into(dir); include("*.so") }
        }
    }
}
android.sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("natives"))
tasks.matching { it.name.contains("merge") && it.name.contains("JniLibFolders") }.configureEach { dependsOn(unpackNatives) }
