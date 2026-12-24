package com.example.desk

/** A senha de números que tira o computador do modo balcão. Só o hash é guardado (veja PasswordHasher). */
object DeskPin {
    const val MIN = 4
    const val MAX = 12

    /** O que entra no campo: só números, até o limite. */
    fun clean(typed: String): String = typed.filter { it in '0'..'9' }.take(MAX)

    fun isValid(pin: String, repeated: String): Boolean = pin.length >= MIN && pin == repeated
}

/**
 * Segura quem tenta adivinhar a senha: depois de [FREE] erros, cada erro novo faz esperar, e a espera dobra
 * até [MAX_WAIT_MS]. [clock] conta o tempo em milissegundos e não pode ser o relógio do sistema, que
 * qualquer um adianta.
 */
class PinGate(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var wrong = 0
    private var openAt: Long? = null

    /** Quanto falta para poder tentar de novo; 0 se já pode. */
    fun waitMs(): Long = openAt?.let { (it - clock()).coerceAtLeast(0) } ?: 0

    fun wrong() {
        wrong++
        if (wrong >= FREE) openAt = clock() + (FIRST_WAIT_MS shl (wrong - FREE).coerceAtMost(10)).coerceAtMost(MAX_WAIT_MS)
    }

    companion object {
        const val FREE = 5
        const val FIRST_WAIT_MS = 30_000L
        const val MAX_WAIT_MS = 300_000L
    }
}
