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
 * qualquer um adianta. Por isso o que se guarda entre uma abertura e outra é [mistakes], e não a hora: quem
 * reabre o programa depois de errar demais começa esperando de novo.
 */
class PinGate(mistakes: Int = 0, private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    /** Erros seguidos até agora. */
    var mistakes = mistakes.coerceAtLeast(0)
        private set
    private var openAt: Long? = waitAfter(this.mistakes)?.let { clock() + it }

    /** Quanto falta para poder tentar de novo; 0 se já pode. */
    fun waitMs(): Long = openAt?.let { (it - clock()).coerceAtLeast(0) } ?: 0

    fun wrong() {
        if (mistakes < Int.MAX_VALUE) mistakes++
        openAt = waitAfter(mistakes)?.let { clock() + it }
    }

    companion object {
        const val FREE = 5
        const val FIRST_WAIT_MS = 30_000L
        const val MAX_WAIT_MS = 300_000L

        private fun waitAfter(mistakes: Int): Long? =
            if (mistakes < FREE) null else (FIRST_WAIT_MS shl (mistakes - FREE).coerceAtMost(10)).coerceAtMost(MAX_WAIT_MS)
    }
}
