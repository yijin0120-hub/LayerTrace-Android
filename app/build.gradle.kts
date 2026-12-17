plugins {
    id("com.android.application") version "9.1.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

// Keep unsigned intermediates out of the folder used for distribution.
if (providers.gradleProperty("layerTraceStageRelease").orNull == "true") {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/staging"))
}

abstract class BundledAssets : DefaultTask() {
    @get:InputFiles abstract val documents: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun copyDocuments() {
        val location = outputDir.get().asFile
        location.mkdirs()
        documents.forEach { it.copyTo(location.resolve(it.name), overwrite = true) }
    }
}

androidComponents.onVariants { variant ->
    val legal = tasks.register<BundledAssets>("copy${variant.name.replaceFirstChar { it.uppercase() }}BundledAssets") {
        documents.from(rootProject.file("LICENSE"), rootProject.file("NOTICE"),
            file("src/test/resources/twisted-vase.stl"),
            file("src/test/resources/colored-instances.3mf"),
            file("src/test/resources/two-plates.gcode.3mf"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(legal, BundledAssets::outputDir)
}

android {
    namespace = "com.layerview.local"
    compileSdk = 37
    ndkVersion = "30.0.16248370"
    defaultConfig {
        applicationId = "com.layerview.local"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildFeatures { compose = true }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.all {
        it.maxHeapSize = "768m"
        it.environment("LAYERTRACE_SAMPLES", System.getenv("LAYERTRACE_SAMPLES") ?: "")
        it.testLogging.showStandardStreams = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.code.gson:gson:2.11.0")
    constraints {
        implementation("com.google.errorprone:error_prone_annotations:2.28.0")
    }
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    val filament = "1.68.5"
    implementation("com.google.android.filament:filament-utils-android:$filament")
    implementation("com.google.android.filament:gltfio-android:$filament")
    implementation("com.google.android.filament:filament-android:$filament")
    testImplementation("junit:junit:4.13.2")
}
