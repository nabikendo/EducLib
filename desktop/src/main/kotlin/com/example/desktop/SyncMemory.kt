package com.example.desktop

import com.example.data.BackupSnapshot
import com.example.sync.SyncBase
import com.example.sync.SyncKey
import com.squareup.moshi.JsonReader
import okio.Buffer

/**
 * O que este computador lembra das sincronizações: a base com cada celular pareado ([SyncBase]) e as fotos que uma
 * pessoa tirou aqui.
 *
 * Fica dentro do próprio arquivo de dados, no campo `sincronizacao`. Num arquivo à parte, voltar a `biblioteca.json.bak`
 * (ou perder o arquivo) faria os registros que faltam parecerem apagados, e o celular os apagaria também. Aqui a base
 * volta junto com os dados dela. O campo não vai nas cópias exportadas, e versões anteriores o ignoram.
 */
internal class SyncMemory(val bases: Map<String, SyncBase> = emptyMap(), val removedPhotos: Set<SyncKey> = emptySet()) {
    fun base(peer: String) = bases[peer] ?: SyncBase.EMPTY
    fun with(peer: String, base: SyncBase) = SyncMemory(bases + (peer to base), removedPhotos)
    fun onlyFor(peers: Set<String>) = SyncMemory(bases.filterKeys { it in peers }, removedPhotos)
    fun renamed(before: BackupSnapshot, after: BackupSnapshot) = SyncMemory(bases.mapValues { it.value.renamed(before, after) }, removedPhotos)
    fun photoRemoved(key: SyncKey, removed: Boolean) = SyncMemory(bases, if (removed) removedPhotos + key else removedPhotos - key)

    /** O arquivo é regravado a cada empréstimo; o texto só é montado de novo quando algo daqui muda. */
    private val field by lazy {
        // Só letras, números e pontuação simples: não precisa de escape.
        val parts = bases.map { (peer, base) -> "\"$peer\":\"${base.encode()}\"" } +
            "\"$PHOTOS\":\"${removedPhotos.filter { SyncKey.isSafe(it.uid) }.joinToString(";") { it.encode() }}\""
        ",\"$FIELD\":{${parts.joinToString(",")}}}"
    }

    fun attachTo(json: String): String = if (bases.isEmpty() && removedPhotos.isEmpty()) json else {
        check(json.endsWith('}'))
        json.dropLast(1) + field
    }

    companion object {
        private const val FIELD = "sincronizacao"
        private const val PHOTOS = "fotosTiradas"

        /** O que não der para ler vale como nada lembrado: a próxima sincronização só soma. */
        fun readFrom(json: String): SyncMemory = runCatching {
            val reader = JsonReader.of(Buffer().writeUtf8(json))
            val bases = mutableMapOf<String, SyncBase>()
            var photos = emptySet<SyncKey>()
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() != FIELD) { reader.skipValue(); continue }
                reader.beginObject()
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    val text = reader.nextString()
                    if (name == PHOTOS) photos = text.split(';').mapNotNull(SyncKey::decode).toSet() else bases[name] = SyncBase.decode(text)
                }
                reader.endObject()
            }
            SyncMemory(bases, photos)
        }.getOrDefault(SyncMemory())
    }
}
