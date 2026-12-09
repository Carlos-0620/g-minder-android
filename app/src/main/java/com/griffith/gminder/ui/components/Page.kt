package com.griffith.gminder.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun Page(title: String, back: (() -> Unit)? = null, onMenu: (() -> Unit)? = null, showTitle: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val scrollState = key(title) { rememberScrollState() }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(scrollState).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (onMenu != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMenu, modifier = Modifier.semantics { contentDescription = "Open menu" }) { ActivityGlyph(ActivityIcon.Menu) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("G-MINDER", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(48.dp))
                }
            } else Text("G-MINDER", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            if (back != null) TextButton(onClick = back) { Text("‹ Back") }
            if (showTitle) Text(title, style = MaterialTheme.typography.headlineLarge)
            content()
        }
    }
}
