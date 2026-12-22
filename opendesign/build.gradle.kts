// Módulo de biblioteca do Open Design para Jetpack Compose.
// No projeto do app: copie a pasta opendesign/ para a raiz, acrescente include(":opendesign") no
// settings.gradle.kts e implementation(project(":opendesign")) nas dependências do app.
// As versões dos plugins vêm do projeto do app (plugins { … apply false } na raiz).
//
// Mesma configuração dos apps que usam o Open Design.
// - Sem org.jetbrains.kotlin.android: o AGP 9 já traz o Kotlin embutido. Num projeto com AGP 8, volte a
//   declarar id("org.jetbrains.kotlin.android") aqui.
// - O BOM do Compose vem do catálogo de versões do app (libs.androidx.compose.bom). Compilado contra um BOM
//   mais velho que o do app, o módulo chamava uma assinatura antiga do ModalBottomSheet e o app fechava com
//   NoSuchMethodError ao abrir o OdFolhaInferior.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.andrexagris.opendesign"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin { jvmToolchain(17) }

dependencies {
    // Mínimo: Compose 1.9 (BOM 2025.08.00), que trouxe Modifier.dropShadow e innerShadow, usados no relevo.
    // O app precisa ter androidx-compose-bom em gradle/libs.versions.toml.
    val bom = platform(libs.androidx.compose.bom)
    api(bom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
