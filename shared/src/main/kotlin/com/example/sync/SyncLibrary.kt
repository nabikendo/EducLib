package com.example.sync

import com.example.data.BackupMerge
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.MergeReport
import com.example.data.MergeResult
import com.example.tools.FORMER_READER
import com.example.tools.KnownInventory
import com.squareup.moshi.JsonReader
import okio.Buffer

/** Os dados de um aparelho e a base com o outro, lidos no mesmo instante. */
class SyncView(val data: BackupSnapshot, val base: SyncBase)

/** O que gravar. [base] nula deixa a base como está. [result] é devolvido a quem chamou. */
class SyncWrite<T>(val data: BackupSnapshot, val base: SyncBase?, val result: T)

/**
 * A foto de um livro ou leitor neste aparelho. [hash] nulo é "sem foto"; aí [removed] diz se uma pessoa a tirou (ou
 * nunca houve), e não que o arquivo se perdeu: arquivo perdido não apaga a foto do outro aparelho.
 * [untouchable] é uma foto que não dá para ler nem trocar aqui (um endereço da internet, de versões antigas).
 */
data class LocalPhoto(val hash: String?, val removed: Boolean = false, val untouchable: Boolean = false)

/** Os dados de um aparelho, vistos pela sincronização. [peer] é a impressão digital da chave do outro aparelho. */
interface SyncLibrary {
    fun read(peer: String): SyncView

    /**
     * Numa gravação só, sem que outra edição entre no meio: lê, chama [change] e grava os dados e a base. Quem saiu
     * dos dados é apagado, com a foto; e as bases com outros aparelhos acompanham as trocas de `uid` ([SyncBase.renamed]).
     */
    fun <T> update(peer: String, change: (SyncView) -> SyncWrite<T>): T

    /** As fotos dos livros e leitores. Quem não tem foto pode faltar aqui. */
    fun photos(): Map<SyncKey, LocalPhoto>

    /** null se a foto não existe mais ou não pode ser lida. */
    fun readPhoto(key: SyncKey): ByteArray?

    /** Troca a foto se ela ainda for a [expected] (null: nenhuma). [bytes] nulo tira a foto. false se não trocou. */
    fun replacePhoto(key: SyncKey, expected: String?, bytes: ByteArray?): Boolean
}

/** Os 16 primeiros bytes do SHA-256: identificam uma foto nos dois aparelhos. */
fun photoHash(bytes: ByteArray): String = hex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes).copyOf(16))

/** O resultado de juntar os dados do outro aparelho, com as exclusões dos dois lados. */
class SyncMerge(
    val data: BackupSnapshot,
    val report: MergeReport,
    /** Apagado lá e agora também aqui. */
    val removed: Set<SyncKey>,
    /** Apagado em um lado, mas mudado ou em uso no outro: fica nos dois. */
    val kept: Set<SyncKey>,
    /** Apagado aqui e sem mudança lá: não volta, e o outro aparelho deve apagar também. */
    val toRemoveThere: Set<SyncKey>
) {
    companion object {
        /**
         * [deletedThere] sai daqui e [ours] diz o que não deve voltar de lá, cada um pelas regras de [SyncDeletions].
         * O que sobra é juntado como na importação de uma cópia ([BackupMerge]). O inventário parte do que está em [ours].
         */
        fun run(
            mine: SyncView, theirs: BackupPayload, deletedThere: Set<SyncKey>, ours: SyncBase, preferIncoming: Boolean, now: Long
        ): SyncMerge {
            val here = SyncDeletions.apply(mine.data, mine.base, deletedThere)
            val there = SyncDeletions.apply(theirs.toSnapshot(), ours, ours.missingIn(mine.data))
            val merged = join(here.data, theirs.with(there.data), preferIncoming, now, ours.inventory)
            return SyncMerge(merged.snapshot, merged.report, here.removed, here.kept + there.kept, there.removed)
        }

        /**
         * A junção de cópias, sem que a virada de ano de um lado tire o nome do histórico de quem continua no outro.
         *
         * A virada apaga o cadastro de quem sai e troca o nome dele por [FORMER_READER] nos empréstimos. Se o cadastro
         * fica (foi mudado no outro aparelho, ou alguém escolheu manter), o histórico tem de ficar com ele: a versão com
         * dono passa a ser a mais nova. Quando o cadastro sai dos dois lados, não há dono e o nome some dos dois.
         */
        fun join(mine: BackupSnapshot, theirs: BackupPayload, preferIncoming: Boolean, now: Long, agreedInventory: KnownInventory? = null): MergeResult {
            val incoming = theirs.toSnapshot()
            fun keepingOwners(data: BackupSnapshot, other: BackupSnapshot): BackupSnapshot {
                val nameless = other.loans.filter { it.borrowerId == null && it.borrowerName == FORMER_READER }.associate { it.uid to it.updatedAt }
                if (nameless.isEmpty()) return data
                val readers = data.borrowers.mapTo(HashSet()) { it.id }
                return data.copy(loans = data.loans.map { loan ->
                    // Um a mais que a outra versão: o relógio deste aparelho pode estar atrasado.
                    nameless[loan.uid]?.takeIf { loan.borrowerId in readers }?.let { loan.copy(updatedAt = maxOf(now, it + 1)) } ?: loan
                })
            }
            return BackupMerge.merge(keepingOwners(mine, incoming), theirs.with(keepingOwners(incoming, mine)), preferIncoming, now, agreedInventory)
        }
    }
}

/**
 * O que a sincronização completa manda a mais, dentro do mesmo JSON dos dados, no campo `sync`. A versão 17.3.0 ignora
 * campos que não conhece, e a falta deste campo diz que o outro aparelho é dela: aí tudo funciona como antes.
 *
 * [inventory] é nulo quando o outro aparelho é da 17.4 ou da 1.9, que não mandam o inventário: ele nem é olhado. Do
 * celular, diz se ele lembra do inventário combinado da última vez; do computador, se o que ele mandou é para os dois
 * (falso: há um diferente em cada aparelho, e cada um fica com o seu).
 */
internal data class SyncExtras(val deleted: Set<SyncKey>, val hasBase: Boolean, val inventory: Boolean? = null) {
    fun attachTo(json: String): String {
        require(json.endsWith('}'))
        // As chaves só têm letras, números e hífen ([SyncKey.isSafe]): não precisam de escape.
        val list = deleted.filter { SyncKey.isSafe(it.uid) }.joinToString(",") { "\"${it.encode()}\"" }
        val counting = inventory?.let { ",\"inventory\":$it" }.orEmpty()
        return json.dropLast(1) + ",\"$FIELD\":{\"base\":$hasBase$counting,\"deleted\":[$list]}}"
    }

    companion object {
        private const val FIELD = "sync"

        fun readFrom(json: String): SyncExtras? {
            val reader = JsonReader.of(Buffer().writeUtf8(json))
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() != FIELD) { reader.skipValue(); continue }
                var hasBase = false
                var inventory: Boolean? = null
                val deleted = mutableSetOf<SyncKey>()
                reader.beginObject()
                while (reader.hasNext()) when (reader.nextName()) {
                    "base" -> hasBase = reader.nextBoolean()
                    "inventory" -> inventory = reader.nextBoolean()
                    "deleted" -> {
                        reader.beginArray()
                        while (reader.hasNext()) SyncKey.decode(reader.nextString())?.let(deleted::add)
                        reader.endArray()
                    }
                    else -> reader.skipValue()
                }
                reader.endObject()
                return SyncExtras(deleted, hasBase, inventory)
            }
            return null
        }
    }
}
