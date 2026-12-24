plugins { kotlin("jvm") version "2.2.21" }
val libs by configurations.creating {
    isCanBeResolved = true; isCanBeConsumed = false
    attributes { attribute(Attribute.of("org.jetbrains.kotlin.platform.type", String::class.java), "jvm"); attribute(Usage.USAGE_ATTRIBUTE, objects.named("java-api")) }
}
dependencies {
    libs("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.10.2")
    libs("org.robolectric:android-all:16-robolectric-13921718")
    libs("com.graviton94.notificationcleaner:notification-cleaner-core")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }; jvmToolchain(21) }
java { targetCompatibility = JavaVersion.VERSION_17 }
sourceSets.main { kotlin.srcDirs("../../app/src/main/java", "stub"); compileClasspath += libs }
