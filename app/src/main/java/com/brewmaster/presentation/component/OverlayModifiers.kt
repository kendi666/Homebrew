package com.brewmaster.presentation.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * For full-screen overlays drawn over a screen: a tap on the dimmed area stops here,
 * so a button underneath (the timer's "Next step") cannot be pressed through it.
 * Buttons inside the overlay still get their taps first.
 */
fun Modifier.blockTouchesBehind(): Modifier = pointerInput(Unit) { detectTapGestures { } }
