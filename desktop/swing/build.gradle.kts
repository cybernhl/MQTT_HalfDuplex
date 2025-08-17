plugins {
    application
    alias(libs.plugins.kotlin.jvm)
}

group = "idv.neo.mqtt.half.duplex"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
    }
}

application {
    mainClass.set("idv.neo.mqtt.half.swing.ApplicationKt")
    val isDevelopment: Boolean = project.ext.has("development")
    applicationDefaultJvmArgs = listOf("-Dio.ktor.development=$isDevelopment")
}

dependencies {
    implementation(projects.shared)
    implementation(projects.common)
    implementation (libs.kotlinx.coroutines.swing)
    implementation (libs.kotlinx.serialization.core)
    implementation (libs.kotlinx.serialization.json)
    implementation (libs.napier)
    implementation ("com.hivemq:hivemq-mqtt-client:1.3.7")
    testImplementation(libs.kotlin.testJunit)
}
