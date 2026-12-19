package com.example.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasswordMigrationTest {
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `configs` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        db = helper.writableDatabase
    }

    @After
    fun tearDown() {
        helper.close()
    }

    @Test
    fun migrationHashesLegacyPlaintextPasswordsAndKeepsOtherConfigs() {
        insert("master_password", "admin123")
        insert("user_password", "aluno-senha")
        insert("user_name", "Ana")

        AppDatabase.MIGRATION_10_11.migrate(db)

        val master = read("master_password")
        val user = read("user_password")
        assertFalse(master == "admin123")
        assertFalse(user == "aluno-senha")
        assertTrue(PasswordHasher.verify("admin123", master))
        assertTrue(PasswordHasher.verify("aluno-senha", user))
        assertEquals("Ana", read("user_name"))
    }

    @Test
    fun migrationIsIdempotent() {
        insert("master_password", "admin123")
        AppDatabase.MIGRATION_10_11.migrate(db)
        val afterFirst = read("master_password")

        AppDatabase.MIGRATION_10_11.migrate(db)

        assertEquals(afterFirst, read("master_password"))
        assertTrue(PasswordHasher.verify("admin123", afterFirst))
    }

    private fun insert(key: String, value: String) {
        db.execSQL("INSERT OR REPLACE INTO `configs` (`key`, `value`) VALUES (?, ?)", arrayOf<Any?>(key, value))
    }

    private fun read(key: String): String? =
        db.query("SELECT `value` FROM `configs` WHERE `key` = ?", arrayOf<Any?>(key)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
}
