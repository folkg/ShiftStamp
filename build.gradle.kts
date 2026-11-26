import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import com.diffplug.gradle.spotless.SpotlessExtension
import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless) apply false
}

val rootLibs = libs
val detektVersion = rootLibs.versions.detekt.get()
val ktlintVersion = rootLibs.versions.ktlint.get()
val detektComposeRules = rootLibs.detekt.compose.rules
val editorConfigFile = rootProject.file(".editorconfig")
val baseDetektConfig = rootProject.file("config/detekt/detekt.yml")
val domainDetektConfig = rootProject.file("config/detekt/detekt-domain.yml")
val noCalendarProviderDetektConfig = rootProject.file("config/detekt/detekt-no-calendar-provider.yml")
val androidLintConfig = rootProject.file("config/lint/lint.xml")

// Format root Gradle scripts as well
apply(plugin = "com.diffplug.spotless")
extensions.configure<SpotlessExtension> {
    kotlinGradle {
        target("*.gradle.kts")
        ktlint(ktlintVersion).setEditorConfigPath(editorConfigFile)
    }
}

val verifyAll =
    tasks.register("verifyAll") {
        group = "verification"
        description = "Runs formatting, Detekt, Android Lint, and all unit tests across every module."
        dependsOn("spotlessCheck")
    }

subprojects {
    if (childProjects.isEmpty()) {
        // 1. Spotless (ktlint) on all Kotlin & Gradle Kotlin DSL files
        apply(plugin = "com.diffplug.spotless")
        extensions.configure<SpotlessExtension> {
            kotlin {
                target("src/**/*.kt")
                targetExclude("**/build/**/*.kt")
                ktlint(ktlintVersion).setEditorConfigPath(editorConfigFile)
                trimTrailingWhitespace()
                endWithNewline()
            }
            kotlinGradle {
                target("*.gradle.kts")
                ktlint(ktlintVersion).setEditorConfigPath(editorConfigFile)
                trimTrailingWhitespace()
                endWithNewline()
            }
        }

        // 2. Detekt + Compose Rules + Module Boundary Overlays
        apply(plugin = "io.gitlab.arturbosch.detekt")
        extensions.configure<DetektExtension> {
            toolVersion = detektVersion
            buildUponDefaultConfig = true
            allRules = false
            parallel = true
            ignoreFailures = false

            val configs =
                buildList {
                    add(baseDetektConfig)
                    if (path == ":core:domain") {
                        add(domainDetektConfig)
                    } else if (path != ":data:calendar-provider") {
                        add(noCalendarProviderDetektConfig)
                    }
                }
            config.setFrom(configs)
        }

        dependencies {
            add("detektPlugins", detektComposeRules)
        }

        tasks.withType<Detekt>().configureEach {
            jvmTarget = "17"
            reports {
                html.required.set(true)
                xml.required.set(true)
                sarif.required.set(true)
                md.required.set(false)
                txt.required.set(false)
            }
        }

        // 3. Strict Kotlin JVM conventions (:core:domain)
        pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
            extensions.configure<KotlinJvmProjectExtension> {
                jvmToolchain(17)
                if (path == ":core:domain") {
                    explicitApi()
                }
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                    allWarningsAsErrors.set(true)
                    freeCompilerArgs.add("-Xjsr305=strict")
                }
            }
            verifyAll.configure {
                dependsOn(tasks.named("test"))
            }
        }

        // 4. Strict Kotlin Android conventions
        pluginManager.withPlugin("org.jetbrains.kotlin.android") {
            extensions.configure<KotlinAndroidProjectExtension> {
                jvmToolchain(17)
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                    allWarningsAsErrors.set(true)
                    freeCompilerArgs.add("-Xjsr305=strict")
                }
            }
        }

        // 5. Strict Android Application conventions (:app)
        pluginManager.withPlugin("com.android.application") {
            extensions.configure<ApplicationExtension> {
                compileSdk = 35
                defaultConfig {
                    minSdk = 26
                    targetSdk = 35
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                lint {
                    warningsAsErrors = true
                    abortOnError = true
                    checkDependencies = true
                    checkReleaseBuilds = true
                    ignoreTestSources = true
                    lintConfig = androidLintConfig
                }
            }
            verifyAll.configure {
                dependsOn(tasks.named("lintDebug"), tasks.named("testDebugUnitTest"))
            }
        }

        // 6. Strict Android Library conventions (:data:local, :data:calendar-provider)
        pluginManager.withPlugin("com.android.library") {
            extensions.configure<LibraryExtension> {
                compileSdk = 35
                defaultConfig {
                    minSdk = 26
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                lint {
                    warningsAsErrors = true
                    abortOnError = true
                    checkDependencies = true
                    checkReleaseBuilds = true
                    ignoreTestSources = true
                    lintConfig = androidLintConfig
                }
            }
            verifyAll.configure {
                dependsOn(tasks.named("lintDebug"), tasks.named("testDebugUnitTest"))
            }
        }

        // Wire per-module static checks into root verifyAll
        verifyAll.configure {
            dependsOn(tasks.named("spotlessCheck"), tasks.named("detekt"))
        }
    }
}
