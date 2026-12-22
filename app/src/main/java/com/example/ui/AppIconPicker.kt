package com.example.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk

/**
 * Ícones do app. Cada opção é um "alias" de MainActivity declarado no AndroidManifest. Só um alias
 * fica habilitado por vez; o Android mostra o ícone do alias ativo na tela inicial.
 */
object AppIconChoices {
    enum class Opcao(val alias: String, val titulo: String, @DrawableRes val fundo: Int, @DrawableRes val frente: Int) {
        PADRAO(".LauncherPadrao", "Original", R.drawable.ic_launcher_background, R.drawable.edulib_icon_foreground),
        ESTANTE(".LauncherEstante", "Estante", R.drawable.ic_launcher_bg_estante, R.drawable.ic_launcher_fg_estante),
        FICHA(".LauncherFicha", "Ficha", R.drawable.ic_launcher_bg_ficha, R.drawable.ic_launcher_fg_ficha),
        MARCADOR(".LauncherMarcador", "Marcador", R.drawable.ic_launcher_bg_marcador, R.drawable.ic_launcher_fg_marcador),
        PILHA(".LauncherPilha", "Pilha", R.drawable.ic_launcher_bg_pilha, R.drawable.ic_launcher_fg_pilha),
        AZUL(".LauncherAzul", "Azul", R.drawable.ic_launcher_bg_azul, R.drawable.ic_launcher_fg_livro_claro),
        AMEIXA(".LauncherAmeixa", "Ameixa", R.drawable.ic_launcher_bg_ameixa, R.drawable.ic_launcher_fg_livro_claro),
        GRAFITE(".LauncherGrafite", "Grafite", R.drawable.ic_launcher_bg_grafite, R.drawable.ic_launcher_fg_livro_claro)
    }

    private fun componentOf(context: Context, opcao: Opcao) =
        ComponentName(context, "com.example${opcao.alias}")

    private fun prefs(context: Context) = context.getSharedPreferences("educlib_icone", Context.MODE_PRIVATE)

    private fun pendente(context: Context): Opcao? =
        prefs(context).getString("escolhido", null)?.let { nome -> Opcao.entries.firstOrNull { it.name == nome } }

    /**
     * Guarda a escolha. A troca fica para quando a pessoa sair do app: desligar o alias por onde ela
     * entrou faz o Android fechar a tela na hora.
     */
    fun escolher(context: Context, opcao: Opcao) {
        prefs(context).edit().putString("escolhido", opcao.name).apply()
    }

    /** Chamado quando o app sai da tela. */
    fun aplicarPendente(context: Context) {
        val opcao = pendente(context) ?: return
        prefs(context).edit().remove("escolhido").commit()
        if (opcao != ativa(context)) selecionar(context, opcao)
    }

    /** O que mostrar como escolhido: a opção pendente ou, sem ela, a que está ativa. */
    fun atual(context: Context): Opcao = pendente(context) ?: ativa(context)

    /** Opção que está ativa agora. O alias padrão vem habilitado pelo manifesto, sem registro explícito. */
    private fun ativa(context: Context): Opcao {
        val pm = context.packageManager
        return Opcao.entries.firstOrNull { opcao ->
            when (pm.getComponentEnabledSetting(componentOf(context, opcao))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> opcao == Opcao.PADRAO
                else -> false
            }
        } ?: Opcao.PADRAO
    }

    /**
     * Ativa a opção escolhida e só depois desativa as outras: na ordem inversa haveria um instante sem
     * nenhum ícone, e alguns launchers tiram o app da tela inicial.
     */
    private fun selecionar(context: Context, escolhida: Opcao) {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(componentOf(context, escolhida), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        Opcao.entries.filter { it != escolhida }.forEach {
            pm.setComponentEnabledSetting(componentOf(context, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}

/** O ícone como aparece na tela inicial. O Android mostra só os 72 dp centrais dos 108 dp do desenho. */
@Composable
fun AppIconImage(opcao: AppIconChoices.Opcao, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(percent = 24))) {
        Image(painterResource(opcao.fundo), contentDescription = null, modifier = Modifier.fillMaxSize().scale(1.5f))
        Image(painterResource(opcao.frente), contentDescription = null, modifier = Modifier.fillMaxSize().scale(1.5f))
    }
}

/** Galeria: mostra o desenho de cada ícone, e tocar nele já troca. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIconGallery(selected: AppIconChoices.Opcao, onSelect: (AppIconChoices.Opcao) -> Unit) {
    SettingsGroup(footer = "O ícone muda quando você sair do EducLib. Se ele sumir da tela inicial, procure na lista de apps.") {
        BoxWithConstraints(Modifier.padding(12.dp)) {
            val columns = (maxWidth / 80.dp).toInt().coerceIn(3, 4)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIconChoices.Opcao.entries.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { opcao ->
                            val active = opcao == selected
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .selectable(selected = active, role = Role.RadioButton) { onSelect(opcao) }
                                    .padding(vertical = 10.dp)
                            ) {
                                AppIconImage(
                                    opcao,
                                    Modifier
                                        .border(3.dp, if (active) LibraryForest else Color.Transparent, RoundedCornerShape(24.dp))
                                        .padding(6.dp)
                                        .size(64.dp)
                                )
                                Text(
                                    opcao.titulo,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) LibraryForestDeep else LibraryInk,
                                    maxLines = 1,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
