plugins {
    kotlin("jvm") version "2.5.0"
    application
}

// El buscador y la elección de letras son los mismos que en Android
sourceSets.main {
    kotlin.srcDir("../app/src/main/java")
    kotlin.include(
        "**/Main.kt",
        "**/Window.kt",
        "**/DesktopUpdates.kt",
        "**/Core.kt",
        "**/MusicExtractor.kt",
        "**/LyricsMatching.kt",
        "**/PodcastRepository.kt",
        "**/PlaybackExtras.kt",
        "**/ListeningStats.kt",
        "**/DiscordPresence.kt"
    )
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("uk.co.caprica:vlcj:4.8.3")
    implementation("com.formdev:flatlaf:3.5.4")
    implementation("org.json:json:20240303")
}

application { mainClass.set("flypi.MainKt") }

// Escribe version.txt con la misma versión que la app de Android
val versionFile by tasks.registering {
    val source = file("../app/build.gradle.kts")
    val out = layout.buildDirectory.dir("version")
    inputs.file(source)
    outputs.dir(out)
    doLast {
        val version = Regex("versionName = \"([^\"]+)\"").find(source.readText())!!.groupValues[1]
        out.get().asFile.resolve("version.txt").writeText(version)
    }
}
sourceSets.main { resources.srcDir(versionFile) }
