plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}
android {
    namespace = "com.pdfmaster.pro"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.pdfmaster.pro"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "0.16.0"
    }
    signingConfigs {
        // Fixed debug-only key so new debug builds install over old ones.
        getByName("debug") { storeFile = file("debug.keystore") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    packaging { resources { excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF" } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.pdfbox)
    implementation(libs.scanner)
    implementation(libs.hilt.navigation)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
}
