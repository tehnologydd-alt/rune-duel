plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val finalAssets = layout.buildDirectory.dir("generated/finalAssets")
val importedEnemyPack = rootProject.file("animated-enemies.zip")
val importedEnemyInstaller = rootProject.file("scripts/install_imported_enemies.py")
val prepareFinalAssets by tasks.registering(Exec::class) {
    val original = layout.projectDirectory.dir("src/main/assets")
    val generator = rootProject.file("scripts/refine_materials.py")
    val checker = rootProject.file("scripts/check_3d_rigs.py")
    inputs.dir(original)
    inputs.files(importedEnemyPack, importedEnemyInstaller)
    inputs.files(generator, checker, rootProject.file("scripts/sculpt_dragon.py"), rootProject.file("scripts/sculpt_guardian.py"), rootProject.file("scripts/detail_guardian.py"), rootProject.file("scripts/bake_guardian_art.py"), rootProject.file("scripts/bake_witch_art.py"), rootProject.file("scripts/bake_dragon_art.py"))
    inputs.files((0..3).map { rootProject.file("art-source/guardian-art.part0$it") })
    inputs.files((0..6).map { rootProject.file("art-source/witch-art.part0$it") })
    inputs.files((0..9).map { rootProject.file("art-source/dragon-art.part0$it") })
    outputs.dir(finalAssets)
    val python = providers.environmentVariable("PYTHON").orElse(if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3").get()
    commandLine(python, generator.absolutePath, "--source", original.asFile.absolutePath, "--output", finalAssets.get().asFile.absolutePath)
    doLast {
        project.exec {
            commandLine(python, importedEnemyInstaller.absolutePath, "--pack", importedEnemyPack.absolutePath, "--output", finalAssets.get().dir("models").asFile.absolutePath)
        }
        project.exec {
            commandLine(python, checker.absolutePath, finalAssets.get().dir("models").asFile.absolutePath)
        }
    }
}
android {
    namespace = "com.tehnologydd.runeduel"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tehnologydd.runeduel"
        minSdk = 26
        targetSdk = 35
        versionCode = if (importedEnemyPack.isFile) 74 else 73
        versionName = if (importedEnemyPack.isFile) "0.10.19" else "0.10.18"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    sourceSets.getByName("main").assets.setSrcDirs(listOf(finalAssets.get().asFile))
}
tasks.named("preBuild").configure { dependsOn(prepareFinalAssets) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(prepareFinalAssets) }
dependencies {
    implementation("com.google.android.filament:filament-android:1.68.2")
    implementation("com.google.android.filament:gltfio-android:1.68.2")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation-core")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
