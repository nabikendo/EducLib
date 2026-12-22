package com.example.ui

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class WelcomeTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun card(id: String) = DeckCard(id, Icons.Outlined.Lock, Color(0xFF1F6B4C), "Título $id", "Texto do cartão $id, com duas linhas para medir.", "Ligar $id", "Ligado $id", "Recusado $id")

    @Test fun asksOnlyWhatThisDeviceCanDo_andIsStillOff() {
        val locks = shadowOf(context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, true)
        locks.setIsDeviceSecure(false)
        assertEquals(listOf(Welcome.REMINDERS, Welcome.CAMERA), Welcome.pending(context))
        locks.setIsDeviceSecure(true)
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        assertEquals(listOf(Welcome.REMINDERS, Welcome.LOCK), Welcome.pending(context))
    }

    @Test fun showsOnce() {
        Welcome.load(context)
        assertTrue(Welcome.visible)
        Welcome.finish(context)
        Welcome.load(context)
        assertFalse(Welcome.visible)
    }

    @Test fun acceptWaitsForTheRealAnswer_thenShowsDone_thenMovesOn() {
        val answer = CompletableDeferred<Boolean>()
        var finished = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { MyApplicationTheme { WelcomeDeck(listOf(card("A"), card("B")), { answer.await() }, { finished++ }) } }
        rule.mainClock.advanceTimeBy(600)
        rule.onRoot().captureRoboImage("build/telas/boas-1.png")
        rule.onNodeWithText("Ligar A").performClick()
        rule.mainClock.advanceTimeBy(3000)
        rule.onNodeWithText("Ligado A").assertDoesNotExist()
        rule.onNodeWithText("Ligar A").assertIsNotEnabled()
        answer.complete(true)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(330)
        rule.onNodeWithText("Ligado A").assertExists()
        rule.onRoot().captureRoboImage("build/telas/boas-2.png")
        rule.mainClock.advanceTimeBy(2500)
        rule.onNodeWithText("Título B").assertExists()
        rule.onNodeWithText("Título A").assertDoesNotExist()
        rule.onNodeWithText("Agora não").performClick()
        rule.mainClock.advanceTimeBy(150)
        rule.onRoot().captureRoboImage("build/telas/boas-3.png")
        rule.mainClock.advanceTimeBy(1500)
        assertEquals(1, finished)
    }

    @Test fun refusal_isSaidPlainly_andDoesNotTrapThePerson() {
        var finished = 0
        rule.setContent { MyApplicationTheme { WelcomeDeck(listOf(card("A")), { false }, { finished++ }) } }
        rule.onNodeWithText("Ligar A").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Recusado A").assertExists()
        rule.onNodeWithText("Ligado A").assertDoesNotExist()
        rule.onNodeWithText("Continuar").performClick()
        rule.waitForIdle()
        assertEquals(1, finished)
    }
}
