/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shown once after a crash, before anything starts playing again. */
@Composable
fun CrashScreen(report: String, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("OpenTV closed unexpectedly", style = MaterialTheme.typography.titleLarge)
        Text("Please send a photo or screenshot of this screen.")
        Button(onClick = onContinue, modifier = Modifier.padding(vertical = 12.dp)) { Text("Continue") }
        Text(
            report,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
        )
    }
}
