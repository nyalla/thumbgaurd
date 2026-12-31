plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.thumbguard.ai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.thumbguard.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.3"
    }
    buildFeatures { viewBinding = true }
    androidResources { noCompress += listOf("task", "mp3") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("com.google.android.material:material:1.12.0")
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.mediapipe:tasks-vision:0.10.20")
}

// Downloads the models at BUILD time if you haven't added your own
val fetchModels = tasks.register("fetchModels") {
    doLast {
        for (name in listOf("face_landmarker", "hand_landmarker")) {
            val target = file("src/main/assets/$name.task")
            if (target.exists()) continue
            target.parentFile.mkdirs()
            val part = file("src/main/assets/$name.part")
            if (part.exists()) part.delete()
            uri("https://storage.googleapis.com/mediapipe-models/$name/$name/float16/1/$name.task")
                .toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(target)) { "Could not save $name.task" }
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchModels) }
