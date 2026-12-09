import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Практична №27: параметри підпису читаються з keystore.properties (файл не комітиться в git).
// Якщо файлу немає (наприклад, у CI без секретів), release-збірка лишається непідписаною.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.example.batterystorage"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.batterystorage"
        minSdk = 24
        targetSdk = 37
        // Практична №27: versionCode зростає з кожним релізом у Play, versionName бачить користувач
        versionCode = 6
        versionName = "1.6.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Практична №25: звіт покриття коду юніт-тестами (createDemoDebugUnitTestCoverageReport)
            enableUnitTestCoverage = true
            buildConfigField("boolean", "MINIFIED", "false")
        }
        release {
            // Практична №27: R8 — видалення невикористаного коду, обфускація; shrinkResources — зайвих ресурсів
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "MINIFIED", "true")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    // Практична №27: два варіанти продукту
    //  demo — з меню демонстрацій практичних робіт (для викладача й тестувальників);
    //  prod — лише продукт для Google Play.
    flavorDimensions += "audience"
    productFlavors {
        create("demo") {
            dimension = "audience"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            resValue("string", "app_name", "BatteryStorage Demo")
            buildConfigField("boolean", "SHOW_DEMOS", "true")
        }
        create("prod") {
            dimension = "audience"
            resValue("string", "app_name", "BatteryStorage")
            buildConfigField("boolean", "SHOW_DEMOS", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    // Compose (версії узгоджує BOM)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Архітектура MVVM: ViewModel, StateFlow, збирання потоків з урахуванням життєвого циклу
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)

    // Дані: Room (KSP) і мережа: Retrofit + Gson
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)

    // Практична №4: мапи та геолокація
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)

    // Практична №5: планування сповіщень і графіки
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.mpandroidchart)

    // Тести: JUnit, корутини, MockWebServer, Robolectric + Roborazzi (знімки екранів)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

tasks.withType<Test>().configureEach {
    systemProperty("roborazzi.test.record", "true")
    maxHeapSize = "3g"
    // Практична №25: детальний вивід у консоль; HTML-звіт — build/reports/tests/
    testLogging {
        events("failed", "skipped")
        showExceptions = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Практична №25: Robolectric завантажує класи власним завантажувачем — без цього JaCoCo
// не врахує їх у покритті. Розширення jacoco AGP додає пізніше, тому налаштовуємо в afterEvaluate.
afterEvaluate {
    tasks.withType<Test>().configureEach {
        extensions.findByType(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java)?.apply {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}
