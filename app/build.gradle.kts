plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "dev.akshobhya.screenlog"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.akshobhya.screenlog"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "0.11.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API", "\"https://api.themoviedb.org/3/\"")
        buildConfigField("String", "IMG", "\"https://image.tmdb.org/t/p/\"")
        buildConfigField("String", "UPDATES", "\"https://api.github.com/repos/phanimapvs/the-watcher/releases/latest\"")
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // Emulator tests point at tools/fake_tmdb.py: -Pfake
            if (project.hasProperty("fake")) {
                buildConfigField("String", "API", "\"http://10.0.2.2:8099/3/\"")
                buildConfigField("String", "IMG", "\"http://10.0.2.2:8099/t/p/\"")
                buildConfigField("String", "UPDATES", "\"http://10.0.2.2:8099/update\"")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
        // Release speed with the test library and local server: only for measuring on the emulator.
        create("bench") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            matchingFallbacks += "release"
            buildConfigField("String", "API", "\"http://10.0.2.2:8099/3/\"")
            buildConfigField("String", "IMG", "\"http://10.0.2.2:8099/t/p/\"")
            buildConfigField("String", "UPDATES", "\"http://10.0.2.2:8099/update\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets { getByName("androidTest").assets.srcDir("$projectDir/schemas") }
    buildFeatures { compose = true; buildConfig = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.03.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.2")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")
    implementation("com.squareup.okhttp3:okhttp:5.1.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.1.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.room:room-testing:2.7.1")
}
