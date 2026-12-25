import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Assinatura da release: no GitHub Actions vem das variáveis de ambiente (secrets do repositório);
// no computador, de um keystore.properties fora do Git (opcional).
val assinatura: Map<String, String?> = run {
    val arquivo = rootProject.file("keystore.properties")
    if (arquivo.exists()) {
        val p = Properties().apply { arquivo.inputStream().use { load(it) } }
        mapOf("arquivo" to p.getProperty("arquivo"), "senha" to p.getProperty("senha"), "alias" to p.getProperty("alias"), "senhaChave" to p.getProperty("senhaChave"))
    } else {
        mapOf(
            "arquivo" to System.getenv("ROTAS_KEYSTORE"), "senha" to System.getenv("ROTAS_KEYSTORE_SENHA"),
            "alias" to System.getenv("ROTAS_CHAVE_ALIAS"), "senhaChave" to System.getenv("ROTAS_CHAVE_SENHA"),
        )
    }
}

android {
    namespace = "io.github.andrexagris.rotas"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.andrexagris.rotas"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.0"
    }

    signingConfigs {
        if (assinatura["arquivo"] != null) {
            create("release") {
                storeFile = file(assinatura["arquivo"]!!)
                storePassword = assinatura["senha"]
                keyAlias = assinatura["alias"]
                keyPassword = assinatura["senhaChave"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        // Testes de tela sem emulador (Robolectric + Roborazzi).
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "1536m"
            // ./gradlew :app:testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta grava uma imagem de cada tela.
            // -PcidadePronta=/arquivo.rotas usa uma cidade preparada de verdade no lugar da inventada.
            for (nome in listOf("fotos", "cidadePronta")) {
                val v = (project.findProperty(nome) as String?).orEmpty()
                it.inputs.property(nome, v)
                it.systemProperty(nome, v)
                if (nome == "fotos" && v.isNotEmpty()) it.systemProperty("roborazzi.test.record", "true")
            }
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
}

kotlin { jvmToolchain(17) }

ksp { arg("room.generateKotlin", "true") }

dependencies {
    implementation(project(":opendesign"))
    implementation(project(":nucleo"))
    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")
    testImplementation("junit:junit:4.13.2")
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
