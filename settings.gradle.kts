dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral() }
}

rootProject.name = "wp-acre"

include("wp-acre-core", "wp-acre-runtime", "wp-acre-bridge", "wp-acre-cli", "wp-acre-distribution")
