import java.security.MessageDigest

plugins { distribution }

val cli = configurations.dependencyScope("cli").get()
val bridge = configurations.dependencyScope("bridge").get()

fun runtimeJars(name: String, scope: Configuration) =
    configurations.resolvable(name) {
        extendsFrom(scope)
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
            attribute(
                LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
                objects.named(LibraryElements.JAR),
            )
        }
    }

val cliJars = runtimeJars("cliJars", cli)
val bridgeJars = runtimeJars("bridgeJars", bridge)

dependencies {
    cli(project(":wp-acre-cli"))
    bridge(project(":wp-acre-bridge"))
}

distributions {
    main {
        distributionBaseName = "wp-acre"
        contents {
            into("bridge") {
                from(project(":wp-acre-bridge").file("src/main/resources/wp-acre.js"))
            }
            into("cli/lib") { from(cliJars) }
            into("bridge/lib") { from(bridgeJars) }
        }
    }
}

val installer = rootProject.layout.projectDirectory.dir("installer")
val npmDir = layout.buildDirectory.dir("npm")
val packageVersion = version.toString()
val archive = tasks.distTar.flatMap { it.archiveFile }

val prepareNpm =
    tasks.register<Sync>("prepareNpm") {
        into(npmDir)
        from(installer) {
            exclude("test/**")
            filesMatching("package.json") {
                filter { it.replace("0.0.0-development", packageVersion) }
            }
        }
        from(archive) { rename { "wp-acre.tar" } }
        inputs.property("packageVersion", packageVersion)
        doLast {
            val file = destinationDir.resolve("wp-acre.tar")
            val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            destinationDir.resolve("sha256").writeText(java.util.HexFormat.of().formatHex(hash))
        }
    }

tasks.register<Exec>("npmPack") {
    dependsOn(prepareNpm)
    workingDir(npmDir)
    val windows = System.getProperty("os.name").startsWith("Windows")
    val command = if (windows) listOf("cmd.exe", "/d", "/c", "npm.cmd") else listOf("npm")
    commandLine(
        command + listOf("pack", "--ignore-scripts", "--pack-destination", "../distributions")
    )
}

tasks.register<Exec>("installerTest") {
    dependsOn(prepareNpm)
    workingDir(installer)
    environment("WP_ACRE_PACKAGE", npmDir.get().asFile)
    commandLine("node", "--test", "test/install.test.mjs")
}
