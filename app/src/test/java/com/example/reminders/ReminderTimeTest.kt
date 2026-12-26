package com.example.reminders

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/** A hora do resumo diário: 9h até alguém escolher outra. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderTimeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun at(day: Int, hour: Int, minute: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, day, hour, minute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    @Before fun startWorkManager() { if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().build()) }
    private fun scheduled() = WorkManager.getInstance(context).getWorkInfosByTag("educlib_daily_return_reminder").get().filter { it.state == WorkInfo.State.ENQUEUED }

    @Test fun labelsReadLikeAClock() {
        assertEquals(listOf("9h", "7h30", "0h05", "23h59"), listOf(9 * 60, 7 * 60 + 30, 5, 23 * 60 + 59).map(::reminderTimeLabel))
    }

    @Test fun nextReminderIsTodayOrTomorrow() {
        assertEquals(at(26, 18, 45), nextReminderAt(18 * 60 + 45, at(26, 10, 0)))
        assertEquals(at(27, 7, 30), nextReminderAt(7 * 60 + 30, at(26, 10, 0)))
        assertEquals("a hora exata já conta como passada", at(27, 10, 0), nextReminderAt(10 * 60, at(26, 10, 0)))
        assertEquals("vira o ano", Calendar.getInstance().apply { timeInMillis = at(31, 7, 0); add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis, nextReminderAt(7 * 60, at(31, 8, 0)))
    }

    @Test fun choosingATimeKeepsItAndMovesTheScheduledReminder() {
        assertEquals(DEFAULT_REMINDER_MINUTE, LoanReminderSettings.minuteOfDay(context))
        LoanReminderSettings.setMinuteOfDay(context, 7 * 60 + 30)
        assertEquals(7 * 60 + 30, LoanReminderSettings.minuteOfDay(context))
        assertTrue("com os lembretes desligados, nada é agendado", scheduled().isEmpty())

        LoanReminderSettings.setEnabled(context, true)
        LoanReminderSettings.setMinuteOfDay(context, 18 * 60 + 45)
        val next = scheduled().single()
        // o agendamento conta a partir do "agora" de cada chamada: um minuto de folga
        assertEquals(nextReminderAt(18 * 60 + 45, System.currentTimeMillis()).toDouble(), next.nextScheduleTimeMillis.toDouble(), 60_000.0)

        LoanReminderSettings.setEnabled(context, false)
        assertTrue(scheduled().isEmpty())
        assertEquals("desligar não esquece a hora", 18 * 60 + 45, LoanReminderSettings.minuteOfDay(context))
    }
}
