plugins {
    id("com.android.application") version "8.7.0"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("com.google.devtools.ksp") version "2.0.21-1.0.28"
}
// Set by CI from the RELEASE_KEYSTORE_BASE64 secret; absent everywhere else.
val releaseKeystore: File? = System.getenv("RELEASE_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "dev.stepwise.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.stepwise.app"
        minSdk = 26
        targetSdk = 35
        // CI numbers each build, so a newer APK installs over an older one; the number is also
        // the GitHub Release tag that Settings > Check for updates compares against.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // The private release key. It lives only in GitHub Actions secrets; CI decodes it to a
    // temporary file and passes the path and password in these variables.
    if (releaseKeystore != null) signingConfigs.create("private") {
        storeFile = releaseKeystore
        storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
        keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "release"
        keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
    }
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        // CI signs with the private key and publishes the APK as a GitHub Release, which
        // Settings > Check for updates installs. Without the key (pull requests, local builds)
        // it falls back to the debug key.
        signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "private" else "debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// CHANGELOG.md at the repository's root is bundled as an asset, so the app can show what's new.
val changelogAssets = layout.buildDirectory.dir("generated/changelog").get().asFile
val copyChangelog = tasks.register<Copy>("copyChangelog") {
    from(rootProject.file("CHANGELOG.md"))
    into(changelogAssets)
}
android.sourceSets.getByName("main").assets.srcDir(changelogAssets)
tasks.named("preBuild") { dependsOn(copyChangelog) }
