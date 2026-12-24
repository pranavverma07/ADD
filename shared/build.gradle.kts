// Plain Kotlin data types used by both the Android app and the server, so the two can never disagree
// about what a request or response looks like.
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "1.8"
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.5.1")
}
