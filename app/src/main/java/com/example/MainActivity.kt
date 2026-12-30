package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.example.data.AppDatabase
import com.example.data.LibraryRepository
import com.example.ui.LibraryApp
import com.example.ui.LibraryViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : FragmentActivity() {
  // Atalho do ícone do app (emprestar, devolver, buscar): a tela consome e limpa.
  private val shortcutState = androidx.compose.runtime.mutableStateOf<String?>(null)

  // Idioma escolhido e letra no tamanho de Ajustes > Tema, para o app inteiro (diálogos inclusive).
  override fun attachBaseContext(newBase: android.content.Context) {
    super.attachBaseContext(
      com.example.ui.theme.Appearance.withTextSize(com.example.ui.AppPrefs.withLanguage(newBase))
    )
  }

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    shortcutState.value = intent.getStringExtra(com.example.ui.SHORTCUT_EXTRA)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    try {
      // Initialize standard offline local storage components
      val database = AppDatabase.getDatabase(this)
      val repository = LibraryRepository(database)
      val viewModelFactory = LibraryViewModel.Factory(repository)
      val viewModel = ViewModelProvider(this, viewModelFactory)[LibraryViewModel::class.java]

      enableEdgeToEdge(
        statusBarStyle = androidx.activity.SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
        ),
        navigationBarStyle = androidx.activity.SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
        )
      )
      com.example.ui.theme.Appearance.load(this)
      com.example.ui.AppPrefs.load(this)
      com.example.ui.AppPrefs.applyRefreshRate(this)
      com.example.ui.pushAppShortcuts(this)
      shortcutState.value = intent?.getStringExtra(com.example.ui.SHORTCUT_EXTRA)
      com.example.ui.KeyboardSettings.load(this)
      com.example.security.AppLock.load(this)
      com.example.security.DeskMode.load(this)
      com.example.security.AppLock.protectWindow(this)
      Thread {
        runCatching { com.example.data.SharedFiles.cleanUp(applicationContext) }
        runCatching { com.example.data.PhotoVault.of(this).sealOld(filesDir) }
      }.start()
      setContent {
        LibraryApp(
          viewModel = viewModel,
          shortcut = shortcutState.value,
          onShortcutDone = { shortcutState.value = null }
        )
      }
    } catch (t: Throwable) {
      android.util.Log.e("MainActivity", "Fatal initialization crash!", t)
      // O stack trace fica apenas no Logcat; a tela mostra só o tipo do erro.
      val errorCode = t.javaClass.simpleName
      enableEdgeToEdge(
        statusBarStyle = androidx.activity.SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
        ),
        navigationBarStyle = androidx.activity.SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
        )
      )
      setContent {
        MyApplicationTheme {
          Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
          ) {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Icon(
                imageVector = Icons.Outlined.Error,
                contentDescription = "Error icon",
                tint = Color(0xFFBA1A1A),
                modifier = Modifier.size(64.dp)
              )
              Spacer(modifier = Modifier.height(16.dp))
              Text(
                text = "Erro Crítico de Inicialização",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Ocorreu um erro ao iniciar os componentes locais offline. Feche e abra o aplicativo novamente. Se o problema continuar, informe o código abaixo ao suporte.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
              )
              Spacer(modifier = Modifier.height(16.dp))
              Card(
                colors = CardDefaults.cardColors(
                  containerColor = Color(0xFFFFF0F0)
                ),
                border = BorderStroke(1.dp, Color(0xFFFFB2B2)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = errorCode,
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = FontFamily.Monospace,
                  color = Color(0xFF8B0000),
                  modifier = Modifier.padding(16.dp)
                )
              }
            }
          }
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    com.example.security.AppLock.onForeground()
  }

  override fun onStop() {
    if (!isChangingConfigurations) {
      com.example.security.AppLock.onBackground()
      com.example.ui.AppIconChoices.aplicarPendente(this)
    }
    super.onStop()
  }
}
