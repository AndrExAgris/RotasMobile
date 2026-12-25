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
    // (com -Drotas.saida=/arquivo.rotas, guarda a cidade preparada, para os testes de tela)
    for (nome in listOf("rotas.cidade", "rotas.saida")) System.getProperty(nome)?.let { systemProperty(nome, it) }
    maxParallelForks = 2
    testLogging { events("failed"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
