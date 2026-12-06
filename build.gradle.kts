plugins {
    java
    application
}

group = "ua.kpi.comsys"
version = "1.0.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get().toInt())
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.bundles.testing)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass = "ua.kpi.comsys.vthreads.PerformanceBenchmarkMain"
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = libs.versions.java.get().toInt()
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Full benchmark with the parameters from the assignment specification
// (10 000 requests, 1 000 warm-up requests, 300-700 ms bureau latency).
// Extra options: ./gradlew run --args="--help"
tasks.named<JavaExec>("run") {
    description = "Runs the full-scale performance benchmark (assignment parameters)."
}

// Scaled-down benchmark that finishes in about a minute: same request count,
// but bureau latency is reduced 10x (30-70 ms).
tasks.register<JavaExec>("benchmarkQuick") {
    group = "application"
    description = "Runs the benchmark with 10x lower bureau latency for a quick check."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = application.mainClass
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    args("--min-delay=30", "--max-delay=70")
}
