plugins {
    java
    id("com.diffplug.spotless") version "8.6.0"
}

group = "io.github.zapolyarnydev"

version = "1.0.0-SNAPSHOT"

java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }

repositories { mavenCentral() }

dependencies {
    val worldPainter = "2.27.1"
    val lombok = "org.projectlombok:lombok:1.18.42"

    compileOnly("org.pepsoft.worldpainter:WPCore:$worldPainter")
    compileOnly("org.pepsoft.worldpainter:WPGUI:$worldPainter") { isTransitive = false }
    compileOnly("org.slf4j:slf4j-api:1.7.36")
    compileOnly("org.jetbrains:annotations:26.0.2")
    compileOnly(lombok)
    annotationProcessor(lombok)

    implementation("com.google.code.gson:gson:2.13.2")
    implementation("info.picocli:picocli:4.7.7")

    testImplementation("org.pepsoft.worldpainter:WPCore:$worldPainter")
    testCompileOnly(lombok)
    testAnnotationProcessor(lombok)
    testImplementation(platform("org.junit:junit-bom:5.14.1"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
}

tasks.test { useJUnitPlatform() }

spotless {
    java {
        googleJavaFormat("1.22.0").aosp()
        removeUnusedImports()
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktfmt("0.54").kotlinlangStyle()
    }
}
