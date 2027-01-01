plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) }

  defaultConfig {
    applicationId = "com.aistudio.biblioteca.vwtpxn"
    minSdk = 24
    targetSdk = 37
    versionCode = 51
    versionName = "17.13.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Canal de atualização: "github" (APK das releases, atualizador no app) ou "play"
    // (Play Store atualiza; sem atualizador do GitHub e sem permissão de instalar apps).
    buildConfigField("String", "UPDATE_CHANNEL", "\"github\"")
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      // R8: encolhe e ofusca o código e tira recursos sem uso. As regras do app estão em proguard-rules.pro.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    // Igual ao release (mesmo R8 e mesmas regras), mas com outro applicationId e a chave de teste: instala ao
    // lado do app oficial, sem tocar nos dados dele. Serve só para testar o R8 num aparelho; nunca publicar.
    create("r8Test") {
      initWith(getByName("release"))
      applicationIdSuffix = ".r8teste"
      versionNameSuffix = "-r8teste"
      signingConfig = signingConfigs.getByName("debugConfig")
    }
    debug {
      if (file("${rootDir}/debug.keystore").exists()) { signingConfig = signingConfigs.getByName("debugConfig") }
    }
    // Igual ao release, para a Play Store: quem atualiza é a loja. O manifesto deste tipo
    // (src/play/AndroidManifest.xml) tira a permissão de instalar apps, e o código esconde
    // o atualizador do GitHub. Gerar com: ./gradlew bundlePlay
    create("play") {
      initWith(getByName("release"))
      buildConfigField("String", "UPDATE_CHANNEL", "\"play\"")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // Os testes de migração leem os esquemas exportados; mudar um deles roda os testes de novo.
      all { it.inputs.dir("schemas") }
    }
  }
  // Código sem dependência de Android, compartilhado com o app de desktop (pasta desktop/).
  sourceSets {
    getByName("main") {
      kotlin.srcDir("../shared/src/main/kotlin")
      // Novidades de cada versão (novidades/NOVIDADES.md): o app mostra o trecho da versão instalada.
      assets.srcDir("../novidades")
      // Resumos prontos dos livros mais comuns (resumos/RESUMOS.txt).
      resources.srcDir("../resumos")
    }
    getByName("test") { kotlin.srcDir("../shared/src/test/kotlin") }
  }
}

// O Room grava o esquema de cada versão do banco em app/schemas. Esses arquivos vão para o git: os testes de
// migração criam bancos das versões antigas a partir deles, e o CI falha se o esquema mudar sem o arquivo novo.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.appcompat)
  implementation(libs.journeyapps.zxing)
  // ARCore opcional: só a varredura 3D da biblioteca usa; o app instala em aparelhos sem RA.
  implementation(libs.google.ar.core)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // Cifra o banco no aparelho (SQLCipher); a chave fica protegida pelo Android Keystore. Veja DatabaseKey.
  implementation(libs.sqlcipher.android)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
