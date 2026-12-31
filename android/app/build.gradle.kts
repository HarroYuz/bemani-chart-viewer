import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

val local = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(local::load)
val signingRoot = rootProject.file(local.getProperty("bemani.signingRoot", "."))
val sharedSigningProperties = signingRoot.resolve("signing/signing.properties")
val sharedSigning = Properties().takeIf { sharedSigningProperties.isFile }?.apply {
    sharedSigningProperties.inputStream().use(::load)
}
val sharedSigningFile = sharedSigning?.getProperty("storeFile")?.let(signingRoot::resolve)

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.harroyuz.bemanichartviewer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.harroyuz.bemanichartviewer"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.4.8"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (sharedSigning != null && sharedSigningFile != null) {
            create("sharedSigningKey") {
                storeFile = sharedSigningFile
                storePassword = sharedSigning.getProperty("storePassword")
                keyAlias = sharedSigning.getProperty("keyAlias")
                keyPassword = sharedSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (sharedSigning != null) signingConfig = signingConfigs.getByName("sharedSigningKey")
        }
        getByName("debug") {
            if (sharedSigning != null) signingConfig = signingConfigs.getByName("sharedSigningKey")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.mozilla:rhino:1.7.15")
    implementation("org.jsoup:jsoup:1.23.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("junit:junit:4.13.2")
}

// Opt-in, offline comparison of public catalog snapshots using the app's real matching code.
tasks.register<JavaExec>("auditCatalog") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.iidxchartviewer.tools.CatalogAudit")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(
            providers.gradleProperty("auditTextage").get(),
            providers.gradleProperty("auditBjm").get(),
            providers.gradleProperty("auditOutput").get(),
        )
    }
}

tasks.register<JavaExec>("auditLibraries") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.bemanichartviewer.SourceAudit")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(providers.gradleProperty("fixtures").get())
    }
}

// Compare chart note times and audio metadata without downloading or packaging songs.
tasks.register<JavaExec>("auditMusic") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.bemanichartviewer.MusicAudit")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(providers.gradleProperty("musicFixtures").get())
    }
}

// Exercise every public score slot without using a player account.
tasks.register<JavaExec>("auditScores") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.bemanichartviewer.ScoreAudit")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(providers.gradleProperty("fixtures").get())
    }
}

// Compare authorized local difficulty-pair charts without loading or rendering music.
tasks.register<JavaExec>("auditGtdrDifficulty") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.bemanichartviewer.GtdrDifficultyAudit")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(
            providers.gradleProperty("instrument").get(),
            providers.gradleProperty("lowerDtx").get(),
            providers.gradleProperty("higherDtx").get(),
            providers.gradleProperty("toleranceMs").orElse("5").get(),
        )
    }
}

// Reproduce the missing full-mix list using local copies of the four public catalogs.
tasks.register<JavaExec>("auditBgmCoverage") {
    dependsOn("compileDebugUnitTestKotlin", "processDebugUnitTestJavaRes")
    mainClass.set("com.harroyuz.bemanichartviewer.BgmCoverage")
    doFirst {
        classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
        args(providers.gradleProperty("fixtures").get(), providers.gradleProperty("auditOutput").get())
    }
}
