package com.example.catalog

import com.example.data.BookEntity
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** O que a consulta precisa saber da biblioteca. Os leitores não estão aqui de propósito. */
class CatalogData(val books: List<BookEntity>, val loans: List<LoanEntity>, val shelves: List<ShelfEntity>, val positions: List<ShelfPositionEntity>) {
    internal fun isSameAs(o: CatalogData) = books === o.books && loans === o.loans && shelves === o.shelves && positions === o.positions
}

/** Liga e desliga a consulta. Vive mais que a tela que a mostra: a biblioteca continua trabalhando enquanto os alunos procuram. */
class CatalogHost(private val data: () -> CatalogData, private val port: Int = CatalogServer.PORT) : AutoCloseable {
    private val _open = MutableStateFlow<OpenCatalog?>(null)
    val open: StateFlow<OpenCatalog?> = _open.asStateFlow()
    private var server: CatalogServer? = null
    private val memory = Any()
    private var last: Pair<CatalogData, PublicCatalog>? = null

    /** Abre a porta e procura os endereços: chame fora da thread da tela. */
    @Synchronized
    fun start() {
        if (server == null) server = CatalogServer(::catalog, port)
        refresh()
    }

    /** O aparelho pode ter trocado de Wi-Fi desde que a consulta foi ligada. */
    @Synchronized
    fun refresh() { server?.let { _open.value = OpenCatalog(it.port, CatalogServer.addresses()) } }

    @Synchronized
    override fun close() {
        server?.close()
        server = null
        _open.value = null
        synchronized(memory) { last = null }
    }

    /** Uma turma procurando junto não refaz a lista a cada pedido: só quando algo mudou. */
    private fun catalog(): PublicCatalog = synchronized(memory) {
        val now = data()
        last?.takeIf { it.first.isSameAs(now) }?.second ?: PublicCatalog(now.books, now.loans, now.shelves, now.positions).also { last = now to it }
    }
}
