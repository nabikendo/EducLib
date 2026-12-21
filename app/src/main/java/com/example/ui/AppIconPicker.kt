package com.example.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ThemeBorder
import com.example.ui.theme.ThemeOnBackground
import com.example.ui.theme.ThemePurplePrimary
import com.example.ui.theme.ThemeSecondaryText

/**
 * Ícones alternativos do app. Cada opção é um "alias" de MainActivity declarado no AndroidManifest.
 * Só um alias fica habilitado por vez; o Android mostra o ícone do alias ativo na tela inicial.
 */
object AppIconChoices {
    enum class Opcao(val alias: String, val titulo: String, val descricao: String) {
        PADRAO(".LauncherPadrao", "Verde", "Ícone original do EducLib"),
        AZUL(".LauncherAzul", "Azul", "Livro aberto com marcador laranja"),
        LARANJA(".LauncherLaranja", "Laranja", "Livro preto com páginas de vidro"),
        CLARO(".LauncherClaro", "Claro", "Arcos azuis sobre cinza claro"),
        GRAFITE(".LauncherGrafite", "Grafite", "Livro aberto sobre fundo escuro")
    }

    private fun componentOf(context: Context, opcao: Opcao) =
        ComponentName(context, "com.example${opcao.alias}")

    /** Opção que está ativa agora. O alias padrão vem habilitado pelo manifesto, sem registro explícito. */
    fun atual(context: Context): Opcao {
        val pm = context.packageManager
        return Opcao.entries.firstOrNull { opcao ->
            when (pm.getComponentEnabledSetting(componentOf(context, opcao))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> opcao == Opcao.PADRAO
                else -> false
            }
        } ?: Opcao.PADRAO
    }

    /** Ativa a opção escolhida e desativa as outras. DONT_KILL_APP evita fechar o app durante a troca. */
    fun selecionar(context: Context, escolhida: Opcao) {
        val pm = context.packageManager
        Opcao.entries.forEach { opcao ->
            val estado = if (opcao == escolhida) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(componentOf(context, opcao), estado, PackageManager.DONT_KILL_APP)
        }
    }
}

/** Cartão para a tela de Ajustes: escolher entre os ícones alternativos do app. */
@Composable
fun AppIconCard() {
    val context = LocalContext.current
    var atual by remember { mutableStateOf(AppIconChoices.atual(context)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, ThemeBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Ícone do app",
                style = MaterialTheme.typography.titleMedium,
                color = ThemeOnBackground
            )
            Text(
                "Escolha a cor do ícone na tela inicial. Pode levar alguns segundos para mudar.",
                style = MaterialTheme.typography.bodySmall,
                color = ThemeSecondaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            AppIconChoices.Opcao.entries.forEach { opcao ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            AppIconChoices.selecionar(context, opcao)
                            atual = opcao
                        }
                        // Área de toque acima de 44 pt, o mínimo recomendado pelo Apple.
                        .padding(vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(opcao.titulo, style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground)
                        Text(opcao.descricao, style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText)
                    }
                    if (opcao == atual) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "${opcao.titulo} selecionado",
                            tint = ThemePurplePrimary
                        )
                    }
                }
            }
        }
    }
}
