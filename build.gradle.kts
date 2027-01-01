plugins { java }

group = "com.aetherium.npc"
version = "1.12.0"

repositories {
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.citizensnpcs.co/repo")
    mavenCentral()
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.+")
    compileOnly("net.citizensnpcs:citizens-main:2.0.44-SNAPSHOT") {
        exclude(group = "*", module = "*")
    }
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(25)) } }

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
