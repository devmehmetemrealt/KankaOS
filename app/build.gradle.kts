plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.kanka.os"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kanka.os"
        minSdk = 31
        targetSdk = 34
        versionCode = 2
        versionName = "0.2"
    }

    // Sabit imza: her CI derlemesi aynı anahtarla imzalanır, güncellemeler üstüne kurulur.
    signingConfigs {
        getByName("debug") {
            storeFile = file("kanka.jks")
            storePassword = "kankaos"
            keyAlias = "kanka"
            keyPassword = "kankaos"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":feature:launcher"))
    implementation(project(":feature:dialer"))
    implementation(project(":feature:keyboard"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:messages"))
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
