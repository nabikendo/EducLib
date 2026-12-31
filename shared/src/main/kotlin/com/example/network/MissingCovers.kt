package com.example.network

import com.example.data.BookEntity
import com.example.data.Isbn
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

/** [cover] é a capa, ou null. [bases] diz quantas bases responderam à última busca: sem capa e com zero, é falta de internet. */
class CoverAnswer<out T : Any>(val cover: T?, val bases: Int)

/**
 * Uma capa para [book], sem perguntar nada a ninguém: a primeira que [download] conseguir baixar. Os endereços montados pelo
 * ISBN vão antes por serem um pedido só; as bases de busca limitam quantos aceitam por minuto. Pelo título, só vale a mesma
 * obra do mesmo autor.
 */
suspend fun <T : Any> findCover(
    book: BookEntity, search: suspend (String) -> SearchOutcome = BookSearch::search, download: suspend (String) -> T?
): CoverAnswer<T> {
    val tried = mutableSetOf<String>()
    suspend fun first(options: List<CoverOption>): T? = options.filter { tried.add(it.url) }.firstNotNullOfOrNull { download(it.url) }
    val isbn = Isbn.toIsbn13(book.isbn)
    var bases = 0
    if (isbn != null) {
        first(BookSearch.directCovers(isbn).reversed())?.let { return CoverAnswer(it, 1) }
        val found = search(isbn)
        bases = found.reached
        first(found.matches.flatMap { it.covers })?.let { return CoverAnswer(it, bases) }
    }
    if (book.title.isNotBlank()) {
        val found = search("${book.title} ${book.author}".trim())
        bases = found.reached
        first(found.matches.filter { BookSearch.sameWork(it, book.title, book.author) }.flatMap { it.covers })?.let { return CoverAnswer(it, bases) }
    }
    return CoverAnswer(null, bases)
}

/** O que aconteceu com a capa de um livro. */
sealed interface CoverResult {
    data object Saved : CoverResult
    /** Não deu para gravar no aparelho. */
    data object NotSaved : CoverResult
    /** [bases] é quantas bases responderam. */
    data class NotFound(val bases: Int) : CoverResult
}

enum class CoverEnd { DONE, STOPPED, NO_ANSWER, NOT_SAVED }

/** Até onde foi a busca. [end] é null enquanto ela corre; [resting], quando ela espera as bases voltarem a responder. */
data class CoverRun(val total: Int, val done: Int = 0, val saved: Int = 0, val end: CoverEnd? = null, val resting: Boolean = false)

/**
 * Baixa as capas de muitos livros, alguns por vez. Cada capa é gravada assim que chega: parar no meio não perde nada.
 *
 * As bases aceitam poucas dezenas de buscas por minuto e depois se calam por um tempo. Um livro sem capa quando faltou alguma
 * base que vinha respondendo não conta como procurado: a busca descansa [restMs] e volta a ele.
 *
 * Tudo aqui corre na thread da tela ([scope]); [fill] é que leva a rede e o disco para outra.
 */
class CoverFiller(private val scope: CoroutineScope, private val restMs: Long = 30_000, private val fill: suspend (BookEntity) -> CoverResult) {
    private val _run = MutableStateFlow<CoverRun?>(null)
    val run: StateFlow<CoverRun?> = _run.asStateFlow()
    private val queue = ArrayDeque<BookEntity>()
    private val known = mutableSetOf<Int>()
    private var job: Job? = null

    /** Começa, ou põe no fim da fila se já estiver correndo. */
    fun start(books: List<BookEntity>) {
        val running = job?.isActive == true && _run.value?.end == null
        if (!running) { queue.clear(); known.clear() }
        val new = books.filter { known.add(it.id) }
        if (new.isEmpty()) return
        queue += new
        if (running) { _run.update { it?.copy(total = it.total + new.size) }; return }
        _run.value = CoverRun(new.size)
        job = scope.launch {
            var end = CoverEnd.DONE
            while (end == CoverEnd.DONE && queue.isNotEmpty()) {
                val again = mutableListOf<BookEntity>()
                end = round(again)
                if (end != CoverEnd.DONE || again.isEmpty()) continue
                _run.update { it?.copy(resting = true) }
                delay(restMs)
                _run.update { it?.copy(resting = false) }
                again.asReversed().forEach(queue::addFirst)
            }
            _run.update { it?.copy(end = end) }
        }
    }

    /** Esvazia a fila, ou para antes se as bases se calarem; [again] recebe os livros que precisam de outra tentativa. */
    private suspend fun round(again: MutableList<BookEntity>): CoverEnd {
        var end = CoverEnd.DONE
        var silent = 0
        // O melhor desta rodada, e não de sempre: uma base que saiu do ar de vez não pode prender a busca.
        var best = 0
        fun mayGoOn() = end == CoverEnd.DONE && again.size < REST_AFTER
        coroutineScope {
            repeat(AT_ONCE) {
                launch {
                    while (mayGoOn()) {
                        val book = queue.removeFirstOrNull() ?: break
                        val result = try { fill(book) } catch (e: CancellationException) { throw e } catch (_: Exception) { CoverResult.NotSaved }
                        if (result is CoverResult.NotFound) {
                            silent = if (result.bases == 0) silent + 1 else 0
                            if (result.bases in 1 until best) { again += book; continue }
                            best = maxOf(best, result.bases)
                        } else silent = 0
                        _run.update { it?.copy(done = it.done + 1, saved = it.saved + if (result == CoverResult.Saved) 1 else 0) }
                        // Sem espaço ou sem internet, insistir nos outros livros só gastaria bateria.
                        if (result == CoverResult.NotSaved) end = CoverEnd.NOT_SAVED else if (silent >= GIVE_UP) end = CoverEnd.NO_ANSWER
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
        _run.update { it?.copy(end = CoverEnd.STOPPED, resting = false) }
    }

    /** Fecha o aviso do que foi feito. */
    fun dismiss() { if (_run.value?.end != null) _run.value = null }

    companion object {
        const val AT_ONCE = 3
        const val GIVE_UP = 4
        const val REST_AFTER = 4
    }
}
