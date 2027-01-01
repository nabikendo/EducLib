package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.security.DatabaseKey
import com.example.security.DatabaseKeyException
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [BookEntity::class, LoanEntity::class, ConfigEntity::class, BorrowerEntity::class, ReservationEntity::class, ShelfEntity::class, ShelfPositionEntity::class, WeeklySuggestionEntity::class], version = 16, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun loanDao(): LoanDao
    abstract fun configDao(): ConfigDao
    abstract fun borrowerDao(): BorrowerDao
    abstract fun reservationDao(): ReservationDao
    abstract fun shelfDao(): ShelfDao
    abstract fun weeklySuggestionDao(): WeeklySuggestionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE borrowers ADD COLUMN blockedUntil INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Table: shelves
                try {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `shelves` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                } catch (e: Exception) {
                    android.util.Log.e("AppDatabase", "Error creating shelves table: ${e.message}")
                }
                
                // Table: shelf_positions
                try {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `shelf_positions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `shelfId` INTEGER NOT NULL, `accessibilityLevel` INTEGER NOT NULL, `coordinate` TEXT NOT NULL, FOREIGN KEY(`shelfId`) REFERENCES `shelves`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_shelf_positions_shelfId` ON `shelf_positions` (`shelfId`)")
                } catch (e: Exception) {
                    android.util.Log.e("AppDatabase", "Error creating shelf_positions table/index: ${e.message}")
                }

                // Alter books table to add JTA and ROOF columns with safety
                val columnsToAlter = listOf(
                    "lastLoanDate" to "INTEGER DEFAULT NULL",
                    "totalLoans" to "INTEGER NOT NULL DEFAULT 0",
                    "useFrequency" to "INTEGER NOT NULL DEFAULT 0",
                    "category" to "TEXT NOT NULL DEFAULT ''",
                    "tipoObra" to "TEXT NOT NULL DEFAULT 'Literário'",
                    "publicoAlvo" to "TEXT NOT NULL DEFAULT 'Geral'",
                    "classificacaoJTA" to "TEXT DEFAULT NULL",
                    "textoJustificativa" to "TEXT DEFAULT NULL",
                    "posicaoEstanteId" to "INTEGER DEFAULT NULL"
                )

                for ((colName, colDef) in columnsToAlter) {
                    try {
                        db.execSQL("ALTER TABLE `books` ADD COLUMN `$colName` $colDef")
                    } catch (e: Exception) {
                        android.util.Log.i("AppDatabase", "Column $colName might already exist: ${e.message}")
                    }
                }
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add photoUri to borrowers table
                try {
                    db.execSQL("ALTER TABLE `borrowers` ADD COLUMN `photoUri` TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    android.util.Log.e("AppDatabase", "photoUri column might already exist: ${e.message}")
                }
                // Create weekly_suggestions table
                try {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `weekly_suggestions` (" +
                          "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                          "`bookId` INTEGER NOT NULL, " +
                          "`bookTitle` TEXT NOT NULL, " +
                          "`bookAuthor` TEXT NOT NULL, " +
                          "`professorName` TEXT NOT NULL, " +
                          "`classRoom` TEXT NOT NULL, " +
                          "`recommendation` TEXT NOT NULL, " +
                          "`createdAt` INTEGER NOT NULL" +
                        ")"
                    )
                } catch (e: Exception) {
                    android.util.Log.e("AppDatabase", "Error creating weekly_suggestions table: ${e.message}")
                }
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Safety migration to prevent data loss on schema bump
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `books` ADD COLUMN `isbn` TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.e("AppDatabase", "isbn column might already exist: ${e.message}")
                }
            }
        }

        /** Layout físico das estantes para o mapa 3D e limpeza de vínculos de posição órfãos. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = listOf(
                    "mapX" to "REAL DEFAULT NULL",
                    "mapZ" to "REAL DEFAULT NULL",
                    "rotationDeg" to "REAL NOT NULL DEFAULT 0.0",
                    "widthM" to "REAL NOT NULL DEFAULT ${ShelfEntity.DEFAULT_WIDTH_M}",
                    "depthM" to "REAL NOT NULL DEFAULT ${ShelfEntity.DEFAULT_DEPTH_M}",
                    "heightM" to "REAL NOT NULL DEFAULT ${ShelfEntity.DEFAULT_HEIGHT_M}",
                    "levelCount" to "INTEGER NOT NULL DEFAULT ${ShelfEntity.DEFAULT_LEVEL_COUNT}",
                    "columnCount" to "INTEGER NOT NULL DEFAULT 1",
                    "layoutSource" to "TEXT NOT NULL DEFAULT ''"
                )
                for ((name, definition) in columns) {
                    db.execSQL("ALTER TABLE `shelves` ADD COLUMN `$name` $definition")
                }
                db.execSQL(
                    "UPDATE `books` SET `posicaoEstanteId` = NULL WHERE `posicaoEstanteId` IS NOT NULL " +
                        "AND `posicaoEstanteId` NOT IN (SELECT `id` FROM `shelf_positions`)"
                )
            }
        }

        /**
         * Senhas de acesso eram gravadas em texto puro na tabela `configs`.
         * Converte para hash PBKDF2 com salt; valores já hasheados ficam intactos.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (key in listOf("master_password", "user_password")) {
                    val stored = db.query("SELECT `value` FROM `configs` WHERE `key` = ? LIMIT 1", arrayOf<Any?>(key)).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    val hashed = PasswordHasher.migrateStoredValue(stored)
                    if (stored != null && hashed != stored) {
                        db.execSQL("UPDATE `configs` SET `value` = ? WHERE `key` = ?", arrayOf<Any?>(hashed, key))
                    }
                }
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reservas antigas entram como WAITING, que é o comportamento de fila que já existia.
                db.execSQL("ALTER TABLE `reservations` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'WAITING'")
            }
        }

        /** Número de páginas do livro, usado no filtro de tamanho. Fica vazio nos livros antigos. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `pageCount` INTEGER DEFAULT NULL")
            }
        }

        /**
         * Empréstimos e reservas passam a apontar para o cadastro do leitor, e não só para o nome. Liga pelo
         * nome quando ele é único; com nomes repetidos, só se a turma desempatar. Na dúvida fica nulo.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val label = "CASE WHEN b.`type` = 'Aluno' THEN 'Aluno - ' || CASE WHEN TRIM(b.`classRoom`) = '' THEN b.`identifier` ELSE b.`classRoom` END " +
                    "ELSE 'Prof - ' || CASE WHEN TRIM(b.`classRoom`) = '' THEN 'Sem Turma' ELSE b.`classRoom` END END"
                for (table in listOf("loans", "reservations")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `borrowerId` INTEGER DEFAULT NULL")
                    val byName = "FROM `borrowers` b WHERE TRIM(b.`name`) = TRIM(`$table`.`borrowerName`) COLLATE NOCASE"
                    for (from in listOf(byName, "$byName AND $label = `$table`.`borrowerClass`")) {
                        db.execSQL("UPDATE `$table` SET `borrowerId` = (SELECT b.`id` $from) WHERE `borrowerId` IS NULL AND (SELECT COUNT(*) $from) = 1")
                    }
                }
            }
        }

        /**
         * Identificador único e data da última alteração, usados para juntar cópias sem sobrescrever.
         * Registros antigos recebem um identificador novo e data 0 ("não alterado desde a migração").
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("books", "loans", "borrowers", "reservations", "shelves", "shelf_positions", "weekly_suggestions")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE `$table` SET `uid` = lower(hex(randomblob(16)))")
                }
            }
        }

        /** O resumo do livro e de onde ele veio. Fica vazio nos livros antigos. */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `summary` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `summarySource` TEXT DEFAULT NULL")
            }
        }

        /**
         * Todas as migrações do app, em ordem. Os testes de migração usam esta mesma lista; uma migração nova
         * entra aqui, e o esquema exportado em app/schemas vai junto no commit.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
            MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16
        )

        const val NAME = "school_library_db"

        fun getDatabase(context: Context): AppDatabase {
            val tempInstance = INSTANCE
            if (tempInstance != null) {
                return tempInstance
            }
            return synchronized(this) {
                INSTANCE ?: openEncrypted(context.applicationContext, NAME).also { INSTANCE = it }
            }
        }

        /**
         * Abre o banco cifrado com o SQLCipher. Um banco em texto (versões até a 17.1) é cifrado antes, por
         * [PlaintextMigration]: se algo der errado, o app abre o banco em texto como antes e tenta de novo na
         * próxima vez, sem perder nada. Um banco já cifrado cuja chave não abre lança exceção e fica intacto.
         */
        internal fun openEncrypted(context: Context, name: String, engine: CipherEngine = SqlCipherEngine): AppDatabase {
            SqlCipherEngine.load()
            val file = context.getDatabasePath(name)
            val migration = PlaintextMigration(engine)
            migration.recover(file)

            if (DatabaseHeader.isPlaintext(file)) {
                val migrated = runCatching {
                    // Banco ainda em texto: nada depende de uma chave antiga, então uma chave danificada é trocada.
                    val key = runCatching { DatabaseKey.existing(context) }.getOrNull() ?: DatabaseKey.create(context)
                    migration.migrate(file, DatabaseKey.passphrase(key))
                }
                if (migrated.isFailure) {
                    android.util.Log.e("AppDatabase", "Could not encrypt the database; keeping it as it was for now.", migrated.exceptionOrNull())
                    // A falha pode ter vindo no meio da troca de arquivos: termina ou desfaz antes de abrir.
                    migration.recover(file)
                    if (DatabaseHeader.isPlaintext(file)) return open(context, name, null)
                }
            }

            return try {
                val key = if (file.exists()) {
                    DatabaseKey.existing(context) ?: throw DatabaseKeyException("O banco está cifrado, mas a chave dele não existe neste aparelho.")
                } else {
                    // Instalação nova: banco e chave nascem juntos.
                    runCatching { DatabaseKey.existing(context) }.getOrNull() ?: DatabaseKey.create(context)
                }
                open(context, name, SupportOpenHelperFactory(DatabaseKey.passphrase(key))).also { migration.cleanUp(file) }
            } catch (e: Throwable) {
                if (!migration.canUndo(file)) throw e
                android.util.Log.e("AppDatabase", "The encrypted database did not open; restoring the original one.", e)
                migration.undo(file)
                open(context, name, null)
            }
        }

        private fun open(context: Context, name: String, factory: SupportSQLiteOpenHelper.Factory?): AppDatabase {
            val instance = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .apply { if (factory != null) openHelperFactory(factory) }
                .build()
            try {
                instance.openHelper.writableDatabase
                return instance
            } catch (e: Throwable) {
                android.util.Log.e("AppDatabase", "Database initialization failed; existing data was not deleted.", e)
                runCatching { instance.close() }
                throw e
            }
        }
    }
}
