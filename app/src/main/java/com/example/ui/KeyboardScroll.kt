package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.util.*

@Composable
fun Modifier.verticalScrollWithKeyboard(state: ScrollState): Modifier {
    val coroutineScope = rememberCoroutineScope()
    return this
        .verticalScroll(state)
        .focusable()
        .onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.DirectionDown -> { coroutineScope.launch { state.scrollBy(150f) }; true }
                    Key.DirectionUp -> { coroutineScope.launch { state.scrollBy(-150f) }; true }
                    Key.PageDown -> { coroutineScope.launch { state.scrollBy(500f) }; true }
                    Key.PageUp -> { coroutineScope.launch { state.scrollBy(-500f) }; true }
                    else -> false
                }
            } else {
                false
            }
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Scroll) {
                        val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        if (delta != 0f) {
                            coroutineScope.launch {
                                state.scrollBy(delta * 100f)
                            }
                        }
                    }
                }
            }
        }
}
