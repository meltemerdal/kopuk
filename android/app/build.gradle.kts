plugins {
    alias(libs.plugins.android.application)
    // google-services.json dosyasını okuyup uygulamayı Firebase projesine bağlar
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.kopuk.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kopuk.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    buildFeatures {
        // XML'deki görünümlere binding.<id> ile güvenli erişim (findViewById yerine)
        viewBinding = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)      // Giriş / kayıt
    implementation(libs.firebase.firestore) // Bulut veritabanı

    // Cihaz özellikleri (Aşama 5): bildirim zamanlama ve QR okuma/üretme
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.zxing.android.embedded)

    // Açılış ekranı (7.2)
    implementation(libs.androidx.core.splashscreen)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}