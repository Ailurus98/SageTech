plugins { alias(libs.plugins.android.application) }
android {
    namespace = "com.example.sagetech"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.sagetech"
        minSdk = 28
        targetSdk = 35
        versionCode = 5
        versionName = "2.3.0"
    }
}

val nativeOutput = layout.buildDirectory.dir("generated/scrollana/jniLibs")
val buildRust by tasks.registering(Exec::class) {
    inputs.files(rootProject.fileTree("native") { exclude("target/**") }, rootProject.file("build-native.ps1"))
    outputs.dir(nativeOutput)
    commandLine("powershell.exe", "-NoProfile", "-File", rootProject.file("build-native.ps1"),
        "-Destination", nativeOutput.get().asFile.absolutePath)
}
android.sourceSets.getByName("main").jniLibs.srcDir(nativeOutput)
tasks.named("preBuild").configure { dependsOn(buildRust) }
