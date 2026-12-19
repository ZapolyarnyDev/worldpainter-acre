plugins { java }

val editorLibs =
    providers.gradleProperty("worldPainterHome").orNull?.let { rootProject.file(it).resolve("lib") }

dependencies {
    implementation(project(":wp-acre-core"))
    implementation(project(":wp-acre-runtime"))

    compileOnly(libs.worldpainter.core)
    compileOnly(libs.worldpainter.gui) { isTransitive = false }
    compileOnly(libs.slf4j)

    testImplementation(project(":wp-acre-cli"))
    testCompileOnly(libs.picocli)
    if (editorLibs == null) {
        testImplementation(libs.worldpainter.core)
        testImplementation(libs.worldpainter.gui) { isTransitive = false }
    } else {
        testImplementation(fileTree(editorLibs) { include("*.jar") })
    }
}

editorLibs?.let { libraries ->
    tasks.test {
        dependsOn(":wp-acre-distribution:installDist")
        val distribution =
            project(":wp-acre-distribution").layout.buildDirectory.dir("install/wp-acre/bridge")
        inputs.dir(libraries)
        inputs.dir(distribution)
        systemProperty("wp.libs", libraries)
        systemProperty("wp.bridge", distribution.get().asFile)
    }
}
