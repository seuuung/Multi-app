import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun resolveSigningProp(key: String): String? {
    return System.getenv(key)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(key)?.takeIf { it.isNotBlank() }
}

val propVersionCode = providers.gradleProperty("versionCode").orNull?.toIntOrNull() ?: 1
val propVersionName = providers.gradleProperty("versionName").orNull?.takeIf { it.isNotBlank() } ?: "1.0.0"
val propDefaultUpdateRepo = providers.gradleProperty("defaultUpdateRepo").orNull?.takeIf { it.isNotBlank() }
    ?: "seuuung/Multi-app"

val releaseKeystorePath = resolveSigningProp("RELEASE_KEYSTORE_PATH")
val releaseKeystorePassword = resolveSigningProp("RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias = resolveSigningProp("RELEASE_KEY_ALIAS")
val releaseKeyPassword = resolveSigningProp("RELEASE_KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

// 원본 앱과 별도 UID로 설치할 작은 실행 패키지. 설치 직전에 기기별 키로 서명한다.
val spaceTemplate by tasks.registering(Sync::class) {
    dependsOn(":space:assembleRelease")
    from(project(":space").layout.buildDirectory.file("outputs/apk/release/space-release-unsigned.apk"))
    rename { "space.bin" }
    into(layout.buildDirectory.dir("generated/spaceAssets"))
}

android {
    namespace = "com.multiclone.app"
    compileSdk = 35
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/spaceAssets"))

    defaultConfig {
        applicationId = "com.multiclone.app"
        minSdk = 29
        targetSdk = 35
        versionCode = propVersionCode
        versionName = propVersionName

        buildConfigField("String", "DEFAULT_UPDATE_REPO", "\"$propDefaultUpdateRepo\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }
}

tasks.named("preBuild") { dependsOn(spaceTemplate) }

tasks.withType<Test>().configureEach {
    val template = layout.buildDirectory.file("generated/spaceAssets/space.bin")
    inputs.file(template).withPropertyName("spaceTemplate")
    dependsOn(spaceTemplate)
    systemProperty("multiclone.spaceTemplate", template.get().asFile.absolutePath)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.webkit)
    implementation(libs.androidx.biometric)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.android.apksig)
    implementation(libs.bouncycastle.bcpkix)
    implementation(libs.bouncycastle.bcprov)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
