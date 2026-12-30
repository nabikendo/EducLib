package com.example.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

/** Extra do intent que diz qual atalho do ícone foi tocado. */
internal const val SHORTCUT_EXTRA = "educlib_atalho"

internal const val SHORTCUT_LEND = "emprestar"
internal const val SHORTCUT_RETURN = "devolver"
internal const val SHORTCUT_SEARCH = "buscar"

/**
 * Atalhos ao segurar o ícone do app: Emprestar, Devolver e Busca global.
 * Dinâmicos (não estáticos) porque o ícone muda de alias conforme a escolha da pessoa;
 * assim os atalhos acompanham qualquer ícone. Nenhum deles pula o bloqueio do app:
 * a tela de bloqueio aparece antes, como numa abertura normal.
 */
internal fun pushAppShortcuts(context: Context) {
    fun shortcut(id: String, label: String, iconRes: Int): ShortcutInfoCompat {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(SHORTCUT_EXTRA, id)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, iconRes))
            .setIntent(intent)
            .build()
    }
    runCatching {
        ShortcutManagerCompat.setDynamicShortcuts(
            context,
            listOf(
                shortcut(SHORTCUT_LEND, tr(context, "Emprestar", "Lend"), R.mipmap.ic_launcher),
                shortcut(SHORTCUT_RETURN, tr(context, "Devolver", "Return"), R.mipmap.ic_launcher),
                shortcut(SHORTCUT_SEARCH, tr(context, "Busca global", "Global search"), R.mipmap.ic_launcher)
            )
        )
    }
}
