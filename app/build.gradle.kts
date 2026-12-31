import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing is loaded from a gitignored keystore.properties (see keystore.properties.example),
// so no signing secrets live in the repo. When it's absent, debug builds and an unsigned release
// still work.
val keystorePropsFile = rootProject.file("keystore.properties")
val hasKeystore = keystorePropsFile.exists()
val keystoreProps = Properties().apply {
    if (hasKeystore) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.example.deskpad"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.deskpad"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.2-a11y"
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkReleaseBuilds = true
        htmlReport = true
        xmlReport = true
        textReport = true
        lintConfig = file("lint.xml")
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }
}

dependencies {
    // No Shizuku / no root: privilege comes from a user-enabled AccessibilityService.
    testImplementation("junit:junit:4.13.2")
}

tasks.register("verifyProjectInvariants") {
    group = "verification"
    description = "Fail if DeskPad privacy, architecture, or wrapper-pin invariants are broken."
    val manifest = file("src/main/AndroidManifest.xml")
    val coreDir = file("src/main/java/com/example/deskpad/core")
    val wrapperProps = rootProject.file("gradle/wrapper/gradle-wrapper.properties")
    inputs.file(manifest)
    inputs.dir(coreDir)
    inputs.file(wrapperProps)
    doLast {
        val manifestText = manifest.readText()
        listOf(
            "android.permission.INTERNET",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.FOREGROUND_SERVICE",
        ).forEach { permission ->
            if (manifestText.contains(permission)) {
                error("Manifest must not declare $permission")
            }
        }
        coreDir.walkTopDown().filter { it.extension == "kt" }.forEach { source ->
            source.readLines().forEachIndexed { index, line ->
                if (Regex("""^\s*import\s+android(\.|x\.)""").containsMatchIn(line)) {
                    error("${source.relativeTo(project.projectDir)}:${index + 1} core must stay framework-free: $line")
                }
            }
        }
        val props = wrapperProps.readText()
        if (!Regex("""(?m)^distributionSha256Sum=[0-9a-f]{64}$""").containsMatchIn(props)) {
            error("gradle-wrapper.properties must pin distributionSha256Sum")
        }
        if (!props.contains("validateDistributionUrl=true")) {
            error("gradle-wrapper.properties must keep validateDistributionUrl=true")
        }
    }
}
