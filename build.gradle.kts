plugins { java }

group = "com.aetherium.npc"
version = "1.7.0"

repositories {
    // Espejo de Maven Central para evitar respuestas HTTP 429.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.citizensnpcs.co/repo")
    mavenCentral()
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    compileOnly("net.citizensnpcs:citizens-main:2.0.44-SNAPSHOT") {
        exclude(group = "*", module = "*")
    }
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
