package com.example.data

import java.io.File
import net.zetetic.database.sqlcipher.SQLiteDatabase

/** A parte da migração que fala com o SQLCipher de verdade. Só roda no aparelho (precisa da biblioteca nativa). */
object SqlCipherEngine : CipherEngine {
    @Volatile private var loaded = false

    fun load() {
        if (!loaded) synchronized(this) { if (!loaded) { System.loadLibrary("sqlcipher"); loaded = true } }
    }

    override fun summary(file: File, passphrase: ByteArray?): DatabaseSummary {
        load()
        val db = SQLiteDatabase.openDatabase(file.path, passphrase ?: ByteArray(0), null, SQLiteDatabase.OPEN_READWRITE, null, null)
        try {
            // Leva para o arquivo principal o que estava no -wal; o que for lido abaixo é o banco inteiro.
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", emptyArray<String>()).use { it.moveToFirst() }
            val schema = db.rawQuery("SELECT type, name, tbl_name, sql FROM sqlite_master ORDER BY type, name", emptyArray<String>()).use { c ->
                buildList { while (c.moveToNext()) add((0 until 4).joinToString("|") { c.getString(it) ?: "" }) }
            }
            val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name", emptyArray<String>()).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
                // android_metadata guarda só o idioma do aparelho e o próprio SQLite pode reescrevê-la ao abrir.
                .filter { it != "android_metadata" }
                .associateWith { name ->
                    db.rawQuery("SELECT * FROM \"${name.replace("\"", "\"\"")}\"", emptyArray<String>()).use { PlaintextMigration.digestRows(it) }
                }
            return DatabaseSummary(db.version, schema, tables)
        } finally {
            db.close()
        }
    }

    override fun export(plain: File, target: File, passphrase: ByteArray, version: Int) {
        load()
        check(plain.isFile) { "O banco em texto não existe." }
        // O ATTACH herda as permissões da conexão: sem CREATE_IF_NECESSARY, o SQLite não cria o arquivo da cópia.
        val db = SQLiteDatabase.openDatabase(plain.path, ByteArray(0), null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY, null, null)
        try {
            db.execSQL("ATTACH DATABASE ? AS cifrado KEY ?", arrayOf<Any?>(target.path, String(passphrase, Charsets.US_ASCII)))
            db.rawQuery("SELECT sqlcipher_export('cifrado')", emptyArray<String>()).use { it.moveToFirst() }
            // O sqlcipher_export copia tabelas, índices e dados, mas não a versão que o Room usa nas migrações.
            db.execSQL("PRAGMA cifrado.user_version = $version")
            db.execSQL("DETACH DATABASE cifrado")
        } finally {
            db.close()
        }
    }
}
