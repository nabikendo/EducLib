package com.example.catalog

import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Serve a consulta do acervo ([catalogPage]) na rede local enquanto está aberta. Não recebe nada além da busca, não grava
 * nada e não atende endereços de fora da rede da escola. [catalog] é chamado a cada pedido, fora da thread da tela.
 */
class CatalogServer(
    private val catalog: () -> PublicCatalog,
    preferredPort: Int = PORT,
    private val clock: () -> Long = System::currentTimeMillis
) : AutoCloseable {
    private val open = AtomicBoolean(true)
    private val server = ServerSocket().apply {
        reuseAddress = true
        // Outra cópia do EducLib pode estar com a porta: aí vale qualquer uma, e o QR leva a certa.
        try { bind(InetSocketAddress(preferredPort), BACKLOG) } catch (_: java.io.IOException) { bind(InetSocketAddress(0), BACKLOG) }
    }
    private val threads = AtomicInteger()
    // Uma turma inteira pode abrir a página junto; o que passar da fila é recusado em vez de travar o aparelho.
    private val workers = ThreadPoolExecutor(WORKERS, WORKERS, 20, TimeUnit.SECONDS, ArrayBlockingQueue(BACKLOG)) { job ->
        Thread(job, "educlib-consulta-${threads.incrementAndGet()}").apply { isDaemon = true }
    }.apply { allowCoreThreadTimeOut(true) }

    val port: Int get() = server.localPort

    init { Thread({ acceptLoop() }, "educlib-consulta").apply { isDaemon = true }.start() }

    private fun acceptLoop() {
        while (open.get()) {
            val socket = try {
                server.accept()
            } catch (_: java.io.IOException) {
                if (!open.get() || server.isClosed) return
                // Falta de memória ou de conexões livres passa; sem a pausa, a espera gastaria o processador.
                Thread.sleep(200)
                continue
            }
            runCatching { workers.execute { socket.use { runCatching { answer(it) } } } }.onFailure { runCatching { socket.close() } }
        }
    }

    private fun answer(socket: Socket) {
        if (!isLocal(socket.inetAddress)) return
        socket.soTimeout = READ_TIMEOUT
        val request = readRequestLine(socket.getInputStream()) ?: return socket.reply("400 Bad Request", "Pedido inválido.")
        val (method, target) = request
        val path = target.substringBefore('?')
        when {
            method != "GET" && method != "HEAD" -> socket.reply("405 Method Not Allowed", "Esta página é só para consulta.")
            path != "/" -> socket.reply("404 Not Found", "Página não encontrada.", head = method == "HEAD")
            else -> {
                val page = catalogPage(catalog(), CatalogQuery.parse(target.substringAfter('?', "")), clock())
                socket.reply("200 OK", page, "text/html; charset=utf-8", head = method == "HEAD")
            }
        }
    }

    /** Lê os cabeçalhos até o fim, para o navegador não ver a conexão cair, mas só usa a primeira linha. */
    private fun readRequestLine(input: InputStream): Pair<String, String>? {
        val until = System.nanoTime() + REQUEST_NANOS
        val text = StringBuilder()
        val buffer = ByteArray(1024)
        while (!text.contains("\r\n\r\n")) {
            if (text.length > MAX_REQUEST || System.nanoTime() > until) return null
            val n = input.read(buffer)
            if (n < 0) return null
            text.append(String(buffer, 0, n, Charsets.ISO_8859_1))
        }
        val parts = text.substring(0, text.indexOf("\r\n")).split(' ')
        return if (parts.size == 3 && parts[2].startsWith("HTTP/1.") && parts[1].startsWith("/")) parts[0] to parts[1] else null
    }

    private fun Socket.reply(status: String, body: String, type: String = "text/plain; charset=utf-8", head: Boolean = false) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'\r\n\r\n"
        getOutputStream().run { write(headers.toByteArray(Charsets.ISO_8859_1)); if (!head) write(bytes); flush() }
        shutdownOutput()
    }

    override fun close() {
        open.set(false)
        runCatching { server.close() }
        workers.shutdownNow()
    }

    companion object {
        const val PORT = 47322
        private const val WORKERS = 8
        private const val BACKLOG = 64
        private const val READ_TIMEOUT = 5_000
        private const val REQUEST_NANOS = 8_000_000_000L
        private const val MAX_REQUEST = 16 * 1024

        internal fun isLocal(address: InetAddress): Boolean = address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
            (address is Inet6Address && (address.address[0].toInt() and 0xFE) == 0xFC)

        /**
         * Endereços deste aparelho na rede local, com o do Wi-Fi primeiro. A internet do chip e as redes de programas de
         * máquina virtual também têm endereço, mas o celular do aluno não chega por eles.
         */
        fun addresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { runCatching { it.isUp && !it.isLoopback && !it.isPointToPoint }.getOrDefault(false) }
                .sortedBy { rank("${it.name} ${it.displayName}".lowercase()) }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.mapNotNull { it.hostAddress }.distinct()
        }.getOrDefault(emptyList())

        internal fun rank(name: String): Int = when {
            VIRTUAL.any { it in name } -> 3
            WIFI.any { it in name } -> 0
            CABLE.any { it in name } -> 1
            else -> 2
        }

        private val VIRTUAL = listOf("virtual", "vmware", "vbox", "hyper-v", "vethernet", "docker", "veth", "br-", "tun", "tap", "rmnet", "ccmni", "wsl")
        private val WIFI = listOf("wlan", "wi-fi", "wifi", "wireless", "802.11", "wlp", "wlx", "swlan", "ap0", "ap_br")
        private val CABLE = listOf("ethernet", "eth", "enp", "eno", "ens", "en0")
    }
}
