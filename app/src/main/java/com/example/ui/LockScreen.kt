package com.example.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.security.AppLock
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryPaper

/** Tela de bloqueio: pede a verificação assim que abre e deixa um botão para tentar de novo. */
@Composable
fun LockScreen() {
    val activity = LocalActivity.current as? FragmentActivity
    var problem by remember { mutableStateOf<String?>(null) }
    val unlock = {
        problem = null
        if (activity != null) AppLock.unlock(activity) { problem = it }
    }
    LaunchedEffect(Unit) { unlock() }
    Box(Modifier.fillMaxSize().background(LibraryPaper).safeDrawingPadding().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 360.dp)) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = LibraryForest, modifier = Modifier.size(40.dp))
            Text(
                "EducLib bloqueado",
                style = MaterialTheme.typography.headlineMedium,
                color = LibraryInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp).semantics { heading() }
            )
            Text(
                "Os dados dos leitores ficam protegidos até você confirmar que é você.",
                style = MaterialTheme.typography.bodyMedium,
                color = LibraryMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
            )
            Button(onClick = unlock, shape = EducShapes.control, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Desbloquear") }
            problem?.let { EducNotice(it, Modifier.padding(top = 16.dp), danger = true) }
        }
    }
}
