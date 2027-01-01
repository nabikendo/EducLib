import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.2.10"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
    id("org.jetbrains.compose") version "1.9.0"
}

group = "com.example"
version = "1.17.0"


// Versão do app gerada a partir de `version`, para o atualizador comparar com as releases.
val generatedVersionDir = layout.buildDirectory.dir("generated/source/appVersion")
val generateAppVersion by tasks.registering {
    val versionName = version.toString()
    val outDir = generatedVersionDir
    inputs.property("version", versionName)
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().file("com/example/desktop/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package com.example.desktop\n\nobject AppVersion {\n    const val NAME = \"$versionName\"\n}\n"
        )
    }
}

tasks.named("compileKotlin") { dependsOn(generateAppVersion) }

sourceSets {
    main {
        kotlin.srcDir("../shared/src/main/kotlin")
        kotlin.srcDir(generatedVersionDir)
        // Novidades de cada versão (novidades/NOVIDADES.md), mostradas depois de atualizar.
        resources.srcDir("../novidades")
        // Resumos prontos dos livros mais comuns (resumos/RESUMOS.txt).
        resources.srcDir("../resumos")
    }
    test { kotlin.srcDir("../shared/src/test/kotlin") }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    // As entidades compartilhadas usam as anotações do Room; no desktop elas são só metadados.
    implementation("androidx.room:room-common:2.7.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    // QR das carteirinhas e código de barras das etiquetas; a mesma versão que o app Android usa.
    implementation("com.google.zxing:core:3.4.1")
    // Busca de livros e capas, com o mesmo código do Android (lá, org.json já vem no sistema).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
    // DPAPI do Windows, que protege a chave dos dados deste computador (veja LocalKeyStore).
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    testImplementation(kotlin("test-junit"))
    // Mede telas de verdade nos testes (por exemplo, se a letra maior chega aos diálogos).
    testImplementation(compose.desktop.uiTestJUnit4)
}

// Os testes guardam a chave dos dados numa pasta própria, sem criar nada em ~/.config ou %APPDATA%.
tasks.test {
    systemProperty("educlib.teste.pastaDaChave", layout.buildDirectory.dir("chave-de-teste").get().asFile.absolutePath)
}

compose.desktop {
    application {
        mainClass = "com.example.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Exe)
            packageName = "EducLib"
            packageVersion = project.version.toString()
            description = "Biblioteca escolar: acervo, leitores, empréstimos e mapa 3D das estantes"
            vendor = "EducLib"
            copyright = "EducLib contributors — GPL-3.0-or-later"
            licenseFile.set(project.file("../LICENSE"))
            // java.logging e jdk.unsupported: usados pelo JNA (DPAPI) no runtime enxuto do instalador.
            // jdk.crypto.ec: as chaves P-256 e o ECDH da sincronização com o celular, e o Ed25519 que confere a
            // assinatura das atualizações. No JDK 17 eles ficam nesse módulo, e o jlink não o inclui sozinho
            // porque o provedor é achado pelo nome do algoritmo.
            // java.xml: leitura das planilhas .xlsx na importação de alunos.
            modules("java.naming", "java.sql", "java.logging", "java.xml", "jdk.unsupported", "jdk.crypto.ec")
            linux {
                packageName = "educlib"
                debPackageVersion = project.version.toString()
                appCategory = "Education"
                menuGroup = "Education"
                shortcut = true
                iconFile.set(project.file("icons/educlib.png"))
            }
            windows {
                menuGroup = "EducLib"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                // Fixo para sempre: permite que versões novas atualizem a instalação existente.
                upgradeUuid = "6f4d0c57-2b1e-4d0a-9a4f-6c9b1e2d7a31"
                iconFile.set(project.file("icons/educlib.ico"))
            }
        }
    }
}

// AppImage para Linux (sem instalação). Usa a saída do createDistributable e o script em packaging/appimage.
tasks.register<Exec>("packageAppImage") {
    description = "Gera o AppImage de Linux a partir do app distribuível"
    group = "compose desktop"
    dependsOn("createDistributable")
    val appDir = layout.buildDirectory.dir("compose/binaries/main/app/EducLib")
    val outDir = layout.buildDirectory.dir("appimage")
    commandLine(
        "bash",
        project.file("packaging/appimage/build-appimage.sh").absolutePath,
        appDir.get().asFile.absolutePath,
        version.toString(),
        outDir.get().asFile.absolutePath,
    )
}
