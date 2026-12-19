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
            into("cli/lib") { from(cliJars) }
            into("bridge/lib") { from(bridgeJars) }
        }
    }
}
