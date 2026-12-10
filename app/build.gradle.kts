plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val photoLimit = providers.gradleProperty("maxPhotos").orElse("6").get().toInt().also { require(it in 1..6) }
android {
    namespace = "com.visionnative.glasses"
    compileSdk = 34
    testOptions { unitTests.isIncludeAndroidResources = true }
    useLibrary("android.test.runner", false)
    useLibrary("android.test.base", false)
    defaultConfig {
        applicationId = "com.visionnative.glasses"
        minSdk = 26
        targetSdk = 34
        versionCode = 19
        versionName = "0.8.0"
        buildConfigField("int", "MAX_PHOTOS", photoLimit.toString())
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        debug { isDebuggable = true }
        release { isMinifyEnabled = false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = true }
}
dependencies {
    implementation("androidx.activity:activity:1.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.5.0")
}
