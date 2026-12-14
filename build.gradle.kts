plugins {
    kotlin("jvm") version "2.0.21"
    `java-library`
    `maven-publish`
}

group = "com.dinilmusick.ultrstarmada"
version = "0.2.0"

repositories {
    mavenCentral()
    val gprUser = project.findProperty("gpr.user") as String? ?: System.getenv("GITHUB_ACTOR")
    val gprKey = project.findProperty("gpr.key") as String? ?: System.getenv("GITHUB_TOKEN")
    for (repo in listOf("GutKT", "KrnlKT", "FrnlKT", "KloksKT", "FloksKT")) {
        maven {
            url = uri("https://maven.pkg.github.com/dinilmusick/$repo")
            credentials {
                username = gprUser
                password = gprKey
            }
        }
    }
}

dependencies {
    api("com.dinilmusick.ultrstarmada:gut-kt:0.2.0")
    api("com.dinilmusick.ultrstarmada:krnl-kt:0.2.0")
    api("com.dinilmusick.ultrstarmada:frnl-kt:0.2.0")
    api("com.dinilmusick.ultrstarmada:kloks-kt:0.2.0")
    api("com.dinilmusick.ultrstarmada:floks-kt:0.2.0")
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(17)
}

tasks.test {
    useJUnitPlatform()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "skipo-kt"
            from(components["java"])
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/dinilmusick/SkipoKT")
            credentials {
                username = project.findProperty("gpr.user") as String? ?: System.getenv("GITHUB_ACTOR")
                password = project.findProperty("gpr.key") as String? ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
