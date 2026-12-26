// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "org.ambienttv.home"
 compileSdk = 35
 defaultConfig { applicationId = "com.couchqueue.photos"; minSdk = 26; targetSdk = 35; versionCode = 3; versionName = "1.0.2" }
 val releaseStore = providers.environmentVariable("AMBIENT_KEYSTORE").orNull
 signingConfigs {
  if (releaseStore != null) create("distribution") {
   storeFile = file(releaseStore)
   storePassword = providers.environmentVariable("AMBIENT_STORE_PASSWORD").get()
   keyAlias = providers.environmentVariable("AMBIENT_KEY_ALIAS").get()
   keyPassword = providers.environmentVariable("AMBIENT_KEY_PASSWORD").get()
  }
 }
 buildTypes { getByName("release") { if (releaseStore != null) signingConfig = signingConfigs.getByName("distribution") } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies { implementation(project(":api")); implementation("com.google.zxing:core:3.5.3"); testImplementation("junit:junit:4.13.2"); testImplementation("org.json:json:20240303") }

// The app carries the same licence files as the repository, shown on its Licenses screen.
abstract class CopyLicenses : DefaultTask() {
 @get:InputFiles abstract val files: ConfigurableFileCollection
 @get:OutputDirectory abstract val output: DirectoryProperty
 @TaskAction fun copy() { val folder = output.get().dir("licenses").asFile.apply { mkdirs() }; files.forEach { it.copyTo(File(folder, it.name), true) } }
}
val copyLicenses = tasks.register<CopyLicenses>("copyLicenses") { files.from(rootProject.files("LICENSE", "LICENSE-APACHE", "NOTICE")) }
androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(copyLicenses, CopyLicenses::output) } }
