plugins {
    java
}

group = "com.kazumiii"
version = "1.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    maven("https://jitpack.io/")
    maven("https://repo.opencollab.dev/main/")
}

dependencies {
    // Paper API (a superset of Spigot's) so the Folia schedulers can be used; the plugin still runs on Spigot.
    compileOnly("io.papermc.paper:paper-api:1.20.4-R0.1-SNAPSHOT")
    // Optional integrations (soft dependencies, only needed to compile).
    compileOnly("me.clip:placeholderapi:2.11.6")
    // Downloaded by the server from plugin.yml "libraries" (MySQL storage)
    compileOnly("com.zaxxer:HikariCP:5.1.0")
    // Bedrock menus through Geyser + Floodgate (optional)
    compileOnly("org.geysermc.floodgate:api:2.2.3-SNAPSHOT")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") {
        isTransitive = false
    }

    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release.set(17)
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") { expand(props) }
    }
    test {
        useJUnitPlatform()
        testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
    jar {
        archiveBaseName.set("RankupGUI")
        archiveClassifier.set("")
    }
}
