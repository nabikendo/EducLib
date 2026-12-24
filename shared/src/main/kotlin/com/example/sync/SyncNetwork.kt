package com.example.sync

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** Um computador que respondeu à procura na rede. */
data class FoundComputer(val name: String, val host: String, val port: Int)

/**
 * Tudo acontece dentro da rede local (o Wi-Fi da escola): o computador escuta numa porta TCP enquanto a tela de
 * sincronização está aberta, e responde a uma procura por difusão UDP para o celular achá-lo sem digitar endereço.
 * Nenhum dado passa por servidor de fora.
 */
object SyncNetwork {
    const val SYNC_PORT = 47320
    const val DISCOVERY_PORT = 47321
    private const val ASK = "EDLS? 1"
    private const val ANSWER = "EDLS! 1 "
    private const val CONNECT_TIMEOUT = 6_000
    /** Inclui o tempo para as pessoas compararem o código de pareamento. */
    const val READ_TIMEOUT = 180_000

    /** O lado do celular. [host] pode ser o que a procura achou ou um endereço digitado. */
    fun sync(host: String, port: Int, session: SyncSession, prompt: SyncPrompt): SyncResult {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host.trim(), port), CONNECT_TIMEOUT)
        } catch (e: Exception) {
            socket.close()
            throw SyncException(
                "Não deu para falar com o computador em ${host.trim()}. Confira se a tela de sincronização está aberta nele e se os dois estão no mesmo Wi-Fi.", e
            )
        }
        return socket.use {
            it.soTimeout = READ_TIMEOUT
            it.tcpNoDelay = true
            session.asClient(it.getInputStream(), it.getOutputStream(), prompt)
        }
    }

    /** Procura computadores com a sincronização aberta, por [waitMs] milissegundos. */
    fun search(waitMs: Int = 1_500): List<FoundComputer> {
        val found = linkedMapOf<String, FoundComputer>()
        DatagramSocket().use { socket ->
            socket.broadcast = true
            val ask = ASK.toByteArray(Charsets.UTF_8)
            for (target in broadcastAddresses()) {
                runCatching { socket.send(DatagramPacket(ask, ask.size, target, DISCOVERY_PORT)) }
            }
            val deadline = System.currentTimeMillis() + waitMs
            val buffer = ByteArray(512)
            while (true) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) break
                socket.soTimeout = left.toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    break
                }
                parseAnswer(packet.data.copyOf(packet.length), packet.address.hostAddress ?: continue)?.let { found[it.host] = it }
            }
        }
        return found.values.toList()
    }

    internal fun answer(name: String, port: Int): ByteArray =
        (ANSWER + port + " " + hex(SyncState.cleanName(name).toByteArray(Charsets.UTF_8))).toByteArray(Charsets.UTF_8)

    internal fun parseAnswer(bytes: ByteArray, host: String): FoundComputer? {
        val text = bytes.toString(Charsets.UTF_8)
        if (!text.startsWith(ANSWER)) return null
        val parts = text.removePrefix(ANSWER).split(' ')
        if (parts.size != 2) return null
        val port = parts[0].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val name = runCatching { SyncState.cleanName(unhex(parts[1]).toString(Charsets.UTF_8)) }.getOrNull() ?: return null
        return FoundComputer(name, host, port)
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val each = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { it.interfaceAddresses.mapNotNull { a -> a.broadcast } }
        }.getOrDefault(emptyList())
        return (each + InetAddress.getByName("255.255.255.255")).distinct()
    }

    /** Endereços IPv4 desta máquina na rede local, para mostrar na tela do computador. */
    fun localAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress || it.isLinkLocalAddress }
            .mapNotNull { it.hostAddress }
    }.getOrDefault(emptyList())
}

/**
 * O lado do computador: escuta enquanto a tela de sincronização está aberta. Atende um aparelho por vez.
 * [close] para de escutar e de responder à procura.
 */
class SyncServer(
    private val session: SyncSession,
    private val name: String,
    private val allowPairing: () -> Boolean,
    private val prompt: SyncPrompt,
    private val onResult: (SyncResult) -> Unit,
    private val onError: (String) -> Unit,
    preferredPort: Int = SyncNetwork.SYNC_PORT,
    discoveryPort: Int = SyncNetwork.DISCOVERY_PORT
) : AutoCloseable {
    private val open = AtomicBoolean(true)
    private val server: ServerSocket = try {
        ServerSocket(preferredPort)
    } catch (_: Exception) {
        ServerSocket(0)
    }
    /** Pode não abrir (outra cópia do EducLib aberta); aí o celular precisa do endereço digitado. */
    private val discovery: DatagramSocket? = runCatching { DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(discoveryPort)) } }.getOrNull()

    val port: Int get() = server.localPort
    val discoverable: Boolean get() = discovery != null

    init {
        Thread({ acceptLoop() }, "educlib-sync").apply { isDaemon = true }.start()
        discovery?.let { socket -> Thread({ answerLoop(socket) }, "educlib-sync-procura").apply { isDaemon = true }.start() }
    }

    private fun acceptLoop() {
        while (open.get()) {
            val socket = try {
                server.accept()
            } catch (e: SocketException) {
                if (open.get()) onError(e.message ?: "A porta de sincronização fechou.")
                return
            }
            socket.use {
                try {
                    it.soTimeout = SyncNetwork.READ_TIMEOUT
                    it.tcpNoDelay = true
                    onResult(session.asServer(it.getInputStream(), it.getOutputStream(), allowPairing(), prompt))
                } catch (e: Exception) {
                    if (open.get()) onError(e.message ?: "A sincronização falhou.")
                }
            }
        }
    }

    private fun answerLoop(socket: DatagramSocket) {
        val buffer = ByteArray(64)
        val ask = "EDLS? 1"
        while (open.get()) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: Exception) {
                return
            }
            if (packet.data.copyOf(packet.length).toString(Charsets.UTF_8) != ask) continue
            val answer = SyncNetwork.answer(name, port)
            runCatching { socket.send(DatagramPacket(answer, answer.size, packet.address, packet.port)) }
        }
    }

    override fun close() {
        open.set(false)
        runCatching { server.close() }
        runCatching { discovery?.close() }
    }
}
