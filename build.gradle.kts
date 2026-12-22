plugins {
    base
    alias(libs.plugins.spotless)
}

val catalog = libs

allprojects {
    group = "io.github.zapolyarnydev"
    version = providers.gradleProperty("releaseVersion").getOrElse("1.0.0-SNAPSHOT")

    apply(plugin = "com.diffplug.spotless")

    spotless {
        kotlinGradle {
            target("*.gradle.kts")
            ktfmt(catalog.versions.ktfmt.get()).kotlinlangStyle()
        }
    }

    pluginManager.withPlugin("java") {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion = JavaLanguageVersion.of(17)
        }

        dependencies {
            "compileOnly"(catalog.annotations)
            "compileOnly"(catalog.lombok)
            "annotationProcessor"(catalog.lombok)
            "testCompileOnly"(catalog.annotations)
            "testCompileOnly"(catalog.lombok)
            "testAnnotationProcessor"(catalog.lombok)
            "testImplementation"(platform(catalog.junit.bom))
            "testImplementation"(catalog.junit.jupiter)
            "testRuntimeOnly"(catalog.junit.launcher)
        }

        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.release = 17
        }

        tasks.withType<Test>().configureEach { useJUnitPlatform() }

        spotless {
            java {
                googleJavaFormat(catalog.versions.googleJavaFormat.get()).aosp()
                removeUnusedImports()
            }
        }
    }
}
