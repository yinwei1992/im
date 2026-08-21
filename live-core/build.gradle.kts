plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.xxx.live.core"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    api(project(":live-api"))
    implementation(project(":live-capture"))
    implementation(project(":live-codec"))
    implementation(project(":live-muxer"))
    implementation(project(":live-protocol-rtmp"))
    implementation(project(":live-network"))
    implementation(project(":live-render"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.camera.view)
    implementation(libs.camera.lifecycle)
    testImplementation(libs.junit)
}
