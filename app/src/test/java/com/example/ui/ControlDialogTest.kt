package com.example.ui
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class ControlDialogTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun a_noField() { rule.setContent { AlertDialog({}, { Text("ok") }, title = { Text("T") }, text = { Text("corpo") }) }; rule.waitForIdle(); println("CONTROLE sem campo: parou") }
    @Test fun b_field() { rule.setContent { AlertDialog({}, { Text("ok") }, title = { Text("T") }, text = { OutlinedTextField("1", {}) }) }; rule.waitForIdle(); println("CONTROLE com campo: parou") }
}
