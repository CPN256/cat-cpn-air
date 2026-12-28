plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.catcpn.air"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.catcpn.air"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/mediapipe"))
}

dependencies {
    implementation("com.google.mediapipe:tasks-vision:0.10.14")
}

val downloadHandLandmarkerModel by tasks.registering {
    val modelFile = layout.buildDirectory.file("generated/mediapipe/hand_landmarker.task")
    outputs.file(modelFile)
    doLast {
        val target = modelFile.get().asFile
        if (!target.exists()) {
            target.parentFile.mkdirs()
            val url = uri("https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task").toURL()
            url.openStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(downloadHandLandmarkerModel) }
