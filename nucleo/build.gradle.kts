// Lógica pura do Rotas (sem Android): leitura dos dados do OpenStreetMap, grafo, busca de endereço,
// Dijkstra, Held-Karp e divisão em carros. Testada na JVM.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin { jvmToolchain(17) }

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    maxHeapSize = "3g"
    // Medição com uma cidade real: ./gradlew :nucleo:test -Drotas.cidade=/caminho/joinville.json
    System.getProperty("rotas.cidade")?.let { systemProperty("rotas.cidade", it) }
    testLogging { events("failed"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
