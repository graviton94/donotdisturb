pluginManagement { repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/"); google(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/") } }
rootProject.name = "acheck"
includeBuild("../../core")
