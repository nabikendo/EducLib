package com.example.data

import android.database.Cursor
import java.io.File
import java.security.MessageDigest

/**
 * Retrato de um banco para conferir a cópia cifrada contra o original: versão, esquema completo
 * (tabelas, índices, gatilhos) e, por tabela, o número de linhas e um resumo SHA-256 do conteúdo.
 */
data class DatabaseSummary(val version: Int, val schema: List<String>, val tables: Map<String, String>)

/** O que a migração precisa do SQLCipher. Nos testes de unidade (JVM, sem a biblioteca nativa) entra um falso. */
interface CipherEngine {
    /** Abre o banco ([passphrase] null = banco em texto) e devolve o retrato dele. */
    fun summary(file: File, passphrase: ByteArray?): DatabaseSummary

    /** Grava em [target] uma cópia cifrada do banco em texto [plain], com a mesma [version]. */
    fun export(plain: File, target: File, passphrase: ByteArray, version: Int)
}

/** A cópia cifrada não bateu com o original; o banco em texto continua intacto. */
class EncryptionMismatchException(message: String) : Exception(message)

/** Todo banco SQLite em texto começa com estes 16 bytes. Um banco do SQLCipher começa com bytes aleatórios. */
object DatabaseHeader {
    private val PLAIN = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun isPlaintext(file: File): Boolean {
        if (!file.isFile || file.length() < PLAIN.size) return false
        val start = ByteArray(PLAIN.size)
        file.inputStream().use { input -> if (input.read(start) != PLAIN.size) return false }
        return start.contentEquals(PLAIN)
    }
}

/**
 * Passa o banco em texto das versões até a 17.1 para um banco cifrado, sem perder nada:
 *
 * 1. faz a cópia cifrada em `<banco>.cifrando` e confere versão, esquema e o conteúdo de cada tabela;
 * 2. só então troca os arquivos: o original vira `<banco>.texto-antigo`, e a cópia toma o nome do banco;
 * 3. o original só é apagado ([cleanUp]) depois que o Room abre o banco cifrado. Se não abrir, [undo]
 *    devolve o original ao lugar.
 *
 * Cada passo deixa os arquivos num estado que [recover] sabe terminar ou desfazer, mesmo se o app for
 * fechado no meio. Em nenhum momento existe só a cópia sem o original conferido.
 */
class PlaintextMigration(private val engine: CipherEngine) {

    fun migrate(db: File, passphrase: ByteArray) {
        val tmp = tmp(db)
        deleteWithSidecars(tmp)
        try {
            val before = engine.summary(db, null)
            engine.export(db, tmp, passphrase, before.version)
            if (!tmp.isFile || DatabaseHeader.isPlaintext(tmp)) throw EncryptionMismatchException("A cópia cifrada não foi criada.")
            val after = engine.summary(tmp, passphrase)
            if (after != before) throw EncryptionMismatchException(describe(before, after))
        } catch (e: Throwable) {
            deleteWithSidecars(tmp)
            throw e
        }
        deleteSidecars(tmp)
        rename(tmp, ready(db))
        rename(db, old(db))
        sidecar(db, "-wal").takeIf { it.exists() }?.let { rename(it, sidecar(old(db), "-wal")) }
        deleteSidecars(db)
        rename(ready(db), db)
    }

    /** Termina ou desfaz uma troca interrompida. Chamar antes de abrir o banco. */
    fun recover(db: File) {
        deleteWithSidecars(tmp(db))
        val ready = ready(db)
        when {
            db.exists() -> if (ready.exists()) ready.delete() // o original ainda está no lugar; a cópia refaz depois
            ready.exists() -> rename(ready, db) // o original já foi para texto-antigo e foi conferido
            old(db).exists() -> restoreOld(db)
        }
    }

    /** Há original guardado para voltar atrás. */
    fun canUndo(db: File): Boolean = old(db).exists()

    /** O banco cifrado não abriu: guarda-o à parte (para análise) e devolve o original ao lugar. */
    fun undo(db: File) {
        check(canUndo(db)) { "Não há banco original para restaurar." }
        val failed = File(db.parentFile, db.name + ".cifrado-falhou")
        deleteWithSidecars(failed)
        if (db.exists()) rename(db, failed)
        deleteSidecars(db)
        restoreOld(db)
    }

    /** O banco cifrado abriu: o original em texto pode ir embora. */
    fun cleanUp(db: File) {
        deleteWithSidecars(old(db))
        deleteWithSidecars(File(db.parentFile, db.name + ".cifrado-falhou"))
    }

    private fun restoreOld(db: File) {
        rename(old(db), db)
        sidecar(old(db), "-wal").takeIf { it.exists() }?.let { rename(it, sidecar(db, "-wal")) }
    }

    private fun describe(before: DatabaseSummary, after: DatabaseSummary): String = buildString {
        append("A cópia cifrada não bateu com o banco original")
        if (before.version != after.version) append("; versão ${before.version} ≠ ${after.version}")
        if (before.schema != after.schema) append("; esquema diferente")
        val tables = (before.tables.keys + after.tables.keys).filter { before.tables[it] != after.tables[it] }
        if (tables.isNotEmpty()) append("; tabelas diferentes: ${tables.sorted().joinToString()}")
    }

    companion object {
        private val SIDECARS = listOf("-journal", "-wal", "-shm")

        fun tmp(db: File) = File(db.parentFile, db.name + ".cifrando")
        fun ready(db: File) = File(db.parentFile, db.name + ".cifrado-pronto")
        fun old(db: File) = File(db.parentFile, db.name + ".texto-antigo")

        private fun sidecar(file: File, suffix: String) = File(file.parentFile, file.name + suffix)
        private fun deleteSidecars(file: File) = SIDECARS.forEach { sidecar(file, it).delete() }
        private fun deleteWithSidecars(file: File) { file.delete(); deleteSidecars(file) }

        private fun rename(from: File, to: File) {
            if (!from.renameTo(to)) throw java.io.IOException("Não foi possível renomear ${from.name} para ${to.name}.")
        }

        /**
         * Resumo das linhas de uma tabela que não depende da ordem delas: um SHA-256 por linha, com o tipo e o
         * valor de cada coluna, e um SHA-256 da lista ordenada desses resumos.
         */
        fun digestRows(cursor: Cursor): String {
            val rows = ArrayList<String>()
            val row = MessageDigest.getInstance("SHA-256")
            while (cursor.moveToNext()) {
                for (i in 0 until cursor.columnCount) {
                    val type = cursor.getType(i)
                    row.update(type.toByte())
                    val bytes = when (type) {
                        Cursor.FIELD_TYPE_NULL -> ByteArray(0)
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i).toString().toByteArray()
                        Cursor.FIELD_TYPE_FLOAT -> java.lang.Double.doubleToRawLongBits(cursor.getDouble(i)).toString().toByteArray()
                        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                        else -> cursor.getString(i).toByteArray(Charsets.UTF_8)
                    }
                    row.update(bytes.size.toString().toByteArray()); row.update(':'.code.toByte()); row.update(bytes)
                }
                rows += row.digest().toHex()
            }
            rows.sort()
            val all = MessageDigest.getInstance("SHA-256")
            rows.forEach { all.update(it.toByteArray()) }
            return "${rows.size}:${all.digest().toHex()}"
        }

        private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    }
}
