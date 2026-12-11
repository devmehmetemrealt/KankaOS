pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "KankaOS"
include(":app")
include(":core:model", ":core:common", ":core:designsystem", ":core:data")
include(":feature:launcher", ":feature:dialer", ":feature:keyboard", ":feature:settings")
include(":feature:contacts", ":feature:notes", ":feature:messages")
