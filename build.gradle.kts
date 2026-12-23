plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

val ktlint =
    configurations.create("ktlint") {
        attributes {
            attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
        }
    }

dependencies {
    ktlint(libs.ktlint)
}

val kotlinFiles = listOf("**/*.kt", "**/*.kts", "!**/build/**")

tasks.register<JavaExec>("ktlintCheck") {
    description = "Checks the Kotlin formatting."
    group = "verification"
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args = kotlinFiles
}

tasks.register<JavaExec>("ktlintFormat") {
    description = "Fixes the Kotlin formatting."
    group = "formatting"
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args = listOf("-F") + kotlinFiles
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
}
