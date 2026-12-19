plugins { java }

dependencies {
    implementation(project(":wp-acre-core"))
    implementation(project(":wp-acre-runtime"))

    compileOnly(libs.worldpainter.core)
    compileOnly(libs.worldpainter.gui) { isTransitive = false }
    compileOnly(libs.slf4j)

    testImplementation(libs.worldpainter.core)
    testImplementation(libs.worldpainter.gui) { isTransitive = false }
}
