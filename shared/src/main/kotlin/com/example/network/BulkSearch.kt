package com.example.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** O que aconteceu com um item da fila. */
sealed interface BulkResult {
    data object Saved : BulkResult
    /** Não deu para gravar no aparelho. */
    data object NotSaved : BulkResult
    /** [bases] é quantas bases responderam. */
    data class NotFound(val bases: Int) : BulkResult
}

enum class BulkEnd { DONE, STOPPED, NO_ANSWER, NOT_SAVED }

/** Até onde foi a busca. [end] é null enquanto ela corre; [resting], quando ela espera as bases voltarem a responder. */
data class BulkRun(val total: Int, val done: Int = 0, val saved: Int = 0, val end: BulkEnd? = null, val resting: Boolean = false)

/**
 * Busca na internet algo para muitos livros, alguns por vez: as capas que faltam ou os livros de uma lista de ISBN. Cada
 * achado é gravado assim que chega: parar no meio não perde nada.
 *
 * As bases aceitam poucas dezenas de buscas por minuto e depois se calam por um tempo. Um item sem resultado quando faltou
 * alguma base que vinha respondendo não conta como procurado: a busca descansa [restMs] e volta a ele.
 *
 * Tudo aqui corre na thread da tela ([scope]); [find] é que leva a rede e o disco para outra.
 */
class BulkSearch<T : Any>(private val scope: CoroutineScope, private val key: (T) -> Any, private val restMs: Long = 30_000, private val find: suspend (T) -> BulkResult) {
    private val _run = MutableStateFlow<BulkRun?>(null)
    val run: StateFlow<BulkRun?> = _run.asStateFlow()
    private val queue = ArrayDeque<T>()
    private val known = mutableSetOf<Any>()
    private var job: Job? = null

    /** Começa, ou põe no fim da fila se já estiver correndo. */
    fun start(items: List<T>) {
        val running = job?.isActive == true && _run.value?.end == null
        if (!running) { queue.clear(); known.clear() }
        val new = items.filter { known.add(key(it)) }
        if (new.isEmpty()) return
        queue += new
        if (running) { _run.update { it?.copy(total = it.total + new.size) }; return }
        _run.value = BulkRun(new.size)
        job = scope.launch {
            var end = BulkEnd.DONE
            while (end == BulkEnd.DONE && queue.isNotEmpty()) {
                val again = mutableListOf<T>()
                end = round(again)
                if (end != BulkEnd.DONE || again.isEmpty()) continue
                _run.update { it?.copy(resting = true) }
                delay(restMs)
                _run.update { it?.copy(resting = false) }
                again.asReversed().forEach(queue::addFirst)
            }
            _run.update { it?.copy(end = end) }
        }
    }

    /** Esvazia a fila, ou para antes se as bases se calarem; [again] recebe os itens que precisam de outra tentativa. */
    private suspend fun round(again: MutableList<T>): BulkEnd {
        var end = BulkEnd.DONE
        var silent = 0
        // O melhor desta rodada, e não de sempre: uma base que saiu do ar de vez não pode prender a busca.
        var best = 0
        fun mayGoOn() = end == BulkEnd.DONE && again.size < REST_AFTER
        coroutineScope {
            repeat(AT_ONCE) {
                launch {
                    while (mayGoOn()) {
                        val item = queue.removeFirstOrNull() ?: break
                        val result = try { find(item) } catch (e: CancellationException) { throw e } catch (_: Exception) { BulkResult.NotSaved }
                        if (result is BulkResult.NotFound) {
                            silent = if (result.bases == 0) silent + 1 else 0
                            if (result.bases in 1 until best) { again += item; continue }
                            best = maxOf(best, result.bases)
                        } else silent = 0
                        _run.update { it?.copy(done = it.done + 1, saved = it.saved + if (result == BulkResult.Saved) 1 else 0) }
                        // Sem espaço ou sem internet, insistir nos outros só gastaria bateria.
                        if (result == BulkResult.NotSaved) end = BulkEnd.NOT_SAVED else if (silent >= GIVE_UP) end = BulkEnd.NO_ANSWER
                    }
                }
            }
        }
        return end
    }

    fun stop() {
        if (job?.isActive != true) return
        job?.cancel()
        queue.clear()
        _run.update { it?.copy(end = BulkEnd.STOPPED, resting = false) }
    }

    /** Fecha o aviso do que foi feito. */
    fun dismiss() { if (_run.value?.end != null) _run.value = null }

    companion object {
        const val AT_ONCE = 3
        const val GIVE_UP = 4
        const val REST_AFTER = 4
    }
}
