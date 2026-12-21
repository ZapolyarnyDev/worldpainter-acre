plugins { java }

dependencies {
    implementation(project(":wp-acre-core"))
    implementation(libs.picocli)
}

tasks.jar {
    manifest.attributes(
        "Main-Class" to "io.github.zapolyarnydev.acre.cli.WpAcre",
        "Implementation-Version" to project.version,
    )
}
