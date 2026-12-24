package com.example.security

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Modo balcão: o app inteiro vira só empréstimo e devolução, para um monitor usar. Fica gravado, então
 * fechar o app e abrir de novo não sai dele; quem sai confirma com o bloqueio do aparelho ([AppLock.confirm]).
 */
object DeskMode {
    private const val PREFS = "educlib_balcao"
    private const val KEY = "aberto"

    var active by mutableStateOf(false)
        private set

    fun load(context: Context) {
        active = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun start(context: Context) = set(context, true)

    fun stop(context: Context) = set(context, false)

    private fun set(context: Context, value: Boolean) {
        active = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}
