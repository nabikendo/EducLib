package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Migração 11 -> 12: a reserva antiga ganha status WAITING e nenhuma coluna existente muda. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReservationStatusMigrationTest {
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `reservations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`bookId` INTEGER NOT NULL, `bookTitle` TEXT NOT NULL, `borrowerName` TEXT NOT NULL, " +
                            "`borrowerClass` TEXT NOT NULL, `requestDate` INTEGER NOT NULL)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        db = helper.writableDatabase
    }

    @After
    fun tearDown() = helper.close()

    @Test
    fun existingReservationsBecomeWaitingAndKeepTheirQueueOrder() {
        db.execSQL("INSERT INTO `reservations` (`bookId`,`bookTitle`,`borrowerName`,`borrowerClass`,`requestDate`) VALUES (1,'Livro 1','Ana','Aluno - 5º A',200)")
        db.execSQL("INSERT INTO `reservations` (`bookId`,`bookTitle`,`borrowerName`,`borrowerClass`,`requestDate`) VALUES (1,'Livro 1','Bruno','Aluno - 5º B',100)")

        AppDatabase.MIGRATION_11_12.migrate(db)

        val rows = mutableListOf<Triple<String, Long, String>>()
        db.query("SELECT `borrowerName`, `requestDate`, `status` FROM `reservations` ORDER BY `requestDate` ASC").use { cursor ->
            while (cursor.moveToNext()) rows += Triple(cursor.getString(0), cursor.getLong(1), cursor.getString(2))
        }
        assertEquals(
            listOf(Triple("Bruno", 100L, "WAITING"), Triple("Ana", 200L, "WAITING")),
            rows
        )
    }
}
