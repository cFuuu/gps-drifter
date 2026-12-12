// Root build file: only declares plugins (versions come from gradle/libs.versions.toml).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kover) apply false
}

// 對所有子模組套用 ktlint，規則由 .editorconfig 控制
subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        baseline.set(file("ktlint-baseline.xml"))
    }
}

// detekt：既有問題以 baseline 凍結，只擋新增問題
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        baseline = file("detekt-baseline.xml")
    }
}

// Kover：僅產生覆蓋率報告（./gradlew koverHtmlReport），不設門檻
subprojects {
    apply(plugin = "org.jetbrains.kotlinx.kover")
}
