import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Developer tools that run on the Mac, never in the app: they build the sample groups and the random-coin
// baseline from real CoinGecko data with the same grading code as the app (:core).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}

application {
    mainClass.set("com.no_cap.tools.sample.MakeSampleKt")
}

// Run on the Mac with COINGECKO_API_KEY in the environment. Extra options: -PtoolArgs="--seed 5 --max-calls 300".
fun JavaExec.toolTask(main: String, vararg defaults: String) {
    group = "tools"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(main)
    workingDir = projectDir
    val extra = (findProperty("toolArgs") as String?)?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
    args(defaults.toList() + extra)
}

tasks.register<JavaExec>("makeSample") {
    description = "Writes app/src/main/assets/sample-groups.json from real CoinGecko history."
    toolTask("com.no_cap.tools.sample.MakeSampleKt", "--out", "${rootProject.projectDir}/app/src/main/assets/sample-groups.json")
}

tasks.register<JavaExec>("makeBaseline") {
    description = "Writes app/src/main/assets/baseline.json from random Solana tokens graded by :core."
    toolTask("com.no_cap.tools.baseline.MakeBaselineKt", "--out", "${rootProject.projectDir}/app/src/main/assets/baseline.json")
}

tasks.register<JavaExec>("makeSnapshot") {
    description = "Writes app/src/main/assets/sample-snapshot.json by grading sample-groups.json via the deployed server."
    toolTask(
        "com.no_cap.tools.snapshot.MakeSnapshotKt",
        "--groups", "${rootProject.projectDir}/app/src/main/assets/sample-groups.json",
        "--baseline", "${rootProject.projectDir}/app/src/main/assets/baseline.json",
        "--out", "${rootProject.projectDir}/app/src/main/assets/sample-snapshot.json",
        "--base-url", "https://no-cap-server.vercel.app",
    )
}
