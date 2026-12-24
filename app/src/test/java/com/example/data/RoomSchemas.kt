package com.example.data

import android.content.Context
import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import org.json.JSONObject

/**
 * Esquemas do banco para os testes de migração.
 *
 * A partir da versão [FIRST_EXPORTED], o Room grava o esquema de cada versão em app/schemas (arquivo
 * `<versão>.json`), e o banco antigo é criado com o SQL desse arquivo. As versões anteriores não têm arquivo:
 * o esquema delas é o da [FIRST_EXPORTED] sem o que cada migração criou ([created]). Isso foi conferido com as
 * entidades no histórico do git para as versões 6 a 14; as versões 4 e 5 seguem só o código das migrações.
 */
object RoomSchemas {
    // Nome escrito à mão (e não AppDatabase::class): a lista de versões é lida antes do Robolectric subir.
    val dir = File("schemas/com.example.data.AppDatabase")

    /** Primeiro esquema exportado pelo Room. */
    const val FIRST_EXPORTED = 15

    /** Versão mais antiga com migração no app (MIGRATION_4_5). */
    const val OLDEST = 4

    private const val TABLE_NAME = "\${TABLE_NAME}"

    /** O que cada migração criou, pela versão de destino. Coluna nula quer dizer a tabela inteira. */
    private val created: Map<Int, List<Pair<String, String?>>> = mapOf(
        5 to listOf("borrowers" to "blockedUntil"),
        6 to listOf<Pair<String, String?>>("shelves" to null, "shelf_positions" to null) +
            listOf(
                "lastLoanDate", "totalLoans", "useFrequency", "category", "tipoObra", "publicoAlvo",
                "classificacaoJTA", "textoJustificativa", "posicaoEstanteId"
            ).map { "books" to it },
        7 to listOf("borrowers" to "photoUri", "weekly_suggestions" to null),
        9 to listOf("books" to "isbn"),
        10 to listOf(
            "mapX", "mapZ", "rotationDeg", "widthM", "depthM", "heightM", "levelCount", "columnCount", "layoutSource"
        ).map { "shelves" to it },
        12 to listOf("reservations" to "status"),
        13 to listOf("books" to "pageCount"),
        14 to listOf("loans" to "borrowerId", "reservations" to "borrowerId"),
        15 to listOf("books", "loans", "borrowers", "reservations", "shelves", "shelf_positions", "weekly_suggestions")
            .flatMap { table -> listOf(table to "uid", table to "updatedAt") }
    )

    class Schema(val version: Int, val statements: List<String>, val setup: List<String>)

    fun exportedVersions(): List<Int> =
        dir.listFiles().orEmpty().mapNotNull { it.name.removeSuffix(".json").toIntOrNull() }.sorted()

    fun latestExported(): Int = exportedVersions().lastOrNull()
        ?: error("Nenhum esquema em ${dir.absolutePath}. Rode o build para o Room exportar o esquema e faça commit de app/schemas.")

    fun schema(version: Int): Schema = if (version >= FIRST_EXPORTED) exported(version) else derived(version)

    /** SQL do arquivo que o Room exportou, como o MigrationTestHelper faria. */
    fun exported(version: Int): Schema {
        val file = File(dir, "$version.json")
        require(file.isFile) { "Falta o esquema ${file.path}. Rode o build e faça commit de app/schemas." }
        val database = JSONObject(file.readText()).getJSONObject("database")
        require(database.getInt("version") == version) { "${file.path} diz versão ${database.getInt("version")}." }
        val statements = mutableListOf<String>()
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            statements += entity.getString("createSql").replace(TABLE_NAME, table)
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) statements += indices.getJSONObject(j).getString("createSql").replace(TABLE_NAME, table)
        }
        val setupQueries = database.optJSONArray("setupQueries")
        val setup = if (setupQueries == null) emptyList() else List(setupQueries.length()) { setupQueries.getString(it) }
        return Schema(version, statements, setup)
    }

    /** Esquema de uma versão sem arquivo: o primeiro exportado, desfazendo de trás para frente o que as migrações criaram. */
    fun derived(version: Int): Schema {
        require(version in OLDEST until FIRST_EXPORTED) { "Sem esquema para a versão $version." }
        var statements = exported(FIRST_EXPORTED).statements
        for (step in FIRST_EXPORTED downTo version + 1) {
            for ((table, column) in created[step].orEmpty()) {
                statements = if (column == null) {
                    statements.filterNot { tableOf(it) == table }
                } else {
                    statements.map { sql ->
                        if (!sql.startsWith("CREATE TABLE") || tableOf(sql) != table) {
                            sql
                        } else {
                            val stripped = sql.replace(Regex(", `$column` [^,)]*"), "")
                            check(stripped != sql) { "A coluna $table.$column não está no esquema $FIRST_EXPORTED: $sql" }
                            stripped
                        }
                    }
                }
            }
        }
        return Schema(version, statements, setup = emptyList())
    }

    fun tableOf(sql: String): String =
        (Regex("^CREATE TABLE (?:IF NOT EXISTS )?`([^`]+)`").find(sql) ?: Regex(" ON `([^`]+)`").find(sql))
            ?.groupValues?.get(1) ?: error("SQL inesperado no esquema: $sql")

    /** Banco de arquivo na versão do esquema, ainda vazio. */
    fun create(context: Context, name: String, schema: Schema): SupportSQLiteOpenHelper {
        context.deleteDatabase(name)
        val callback = object : SupportSQLiteOpenHelper.Callback(schema.version) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                (schema.statements.sortedBy { it.startsWith("CREATE INDEX") } + schema.setup).forEach(db::execSQL)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                error("O banco de teste é criado direto na versão ${schema.version}.")
        }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(callback).build()
        )
    }

    fun userTables(db: SupportSQLiteDatabase): List<String> = db.query(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' " +
            "AND name NOT IN ('android_metadata', 'room_master_table') ORDER BY name"
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    /** Nome e tipo de cada coluna, na ordem da tabela. */
    fun columns(db: SupportSQLiteDatabase, table: String): List<Pair<String, String>> =
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(1) to cursor.getString(2)) }
        }

    /** Todas as linhas, pela chave primária, com cada valor no tipo em que o SQLite o guardou. */
    fun rows(db: SupportSQLiteDatabase, table: String): List<Map<String, Any?>> =
        db.query("SELECT * FROM `$table` ORDER BY 1").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add((0 until cursor.columnCount).associate { cursor.getColumnName(it) to cursor.value(it) })
            }
        }

    private fun Cursor.value(index: Int): Any? = when (getType(index)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(index)
        Cursor.FIELD_TYPE_BLOB -> getBlob(index).toList()
        else -> getString(index)
    }
}
