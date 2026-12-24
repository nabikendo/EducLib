package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** O esquema exportado em app/schemas é o mesmo que o app usa, e toda versão antiga tem migração. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomSchemaFileTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun currentVersion(): Int {
        val room = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        return room.openHelper.writableDatabase.version.also { room.close() }
    }

    @Test
    fun latestExportedSchema_isTheOneTheAppUses() {
        val current = currentVersion()
        assertEquals("app/schemas precisa do esquema da versão atual do banco", current, RoomSchemas.latestExported())

        // Criado com o SQL do arquivo e aberto sem migração: o Room compara a assinatura do esquema e recusa se diferir.
        val name = "esquema-atual.db"
        RoomSchemas.create(context, name, RoomSchemas.exported(current)).apply { writableDatabase; close() }
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            room.openHelper.writableDatabase
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun everyOldVersionHasAMigrationToTheNext() {
        val current = currentVersion()
        assertEquals(
            (RoomSchemas.OLDEST until current).map { it to it + 1 },
            AppDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }
        )
        // Toda versão exportada tem arquivo, sem buraco entre a primeira e a atual.
        assertEquals((RoomSchemas.FIRST_EXPORTED..current).toList(), RoomSchemas.exportedVersions())
    }
}
