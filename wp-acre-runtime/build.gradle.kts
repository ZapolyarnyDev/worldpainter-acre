plugins { `java-library` }

dependencies {
    implementation(project(":wp-acre-core"))
    testImplementation(libs.worldpainter.core)
}
