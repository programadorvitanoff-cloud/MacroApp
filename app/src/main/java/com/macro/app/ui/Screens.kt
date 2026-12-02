package com.macro.app.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.macro.app.core.EngineState
import com.macro.app.data.Macro
import com.macro.app.data.Step

@Composable
fun MacroTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun MacroApp(vm: MacroViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val engine by vm.engine.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Inicio") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                    label = { Text("Macros") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (tab == 0) HomeScreen(vm, engine) else MacrosScreen(vm, engine)
        }
    }
}

@Composable
fun HomeScreen(vm: MacroViewModel, s: EngineState) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Macro", style = MaterialTheme.typography.headlineLarge)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (s.serviceOn) "Servicio activo ✔" else "Servicio inactivo",
                    style = MaterialTheme.typography.titleMedium
                )
                if (!s.serviceOn) {
                    Text(
                        "1. Abre Accesibilidad y activa “Macro”.\n" +
                            "2. Si Android lo bloquea: Info de la app → ⋮ → Permitir ajustes restringidos, y reintenta.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Abrir Accesibilidad")
                    }
                } else {
                    Button(onClick = { if (s.overlayShown) vm.hideOverlay() else vm.showOverlay() }) {
                        Text(if (s.overlayShown) "Ocultar panel flotante" else "Mostrar panel flotante")
                    }
                    Text("Círculos en el panel: ${s.draftCount}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (s.serviceOn) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Último click detectado", style = MaterialTheme.typography.titleMedium)
                    val l = s.last
                    if (l == null) {
                        Text("Toca algo en cualquier app y aparece acá en tiempo real.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(l.label, style = MaterialTheme.typography.bodyLarge)
                        Text("(${l.x}, ${l.y}) · ${l.pkg}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (s.playing) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (s.stepIndex < 0) "Empieza en 3 s: abre tu app…" else "Reproduciendo ${s.playingName} · paso ${s.stepIndex + 1}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(onClick = { vm.stop() }) { Text("Detener") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Panel flotante", style = MaterialTheme.typography.titleMedium)
                Text(
                    "＋ círculo manual · 📍 círculo en tu último click · ⏺ grabar (toques, pulsación larga y swipes) · " +
                        "▶ reproducir · 🔁 bucle · ⏱ espera · 💾 guardar · 🗑 borrar · ✕ ocultar.\n\n" +
                        "Arrastra un círculo para moverlo. Mantén presionado un círculo para borrarlo. " +
                        "Rojo = toque, verde = pulsación larga, azul = swipe.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
fun MacrosScreen(vm: MacroViewModel, s: EngineState) {
    val macros by vm.macros.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Macro?>(null) }

    if (macros.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Aún no hay macros.\nEn el panel flotante agrega círculos o graba, y toca 💾.",
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(macros, key = { it.id }) { m ->
                MacroCard(m, s, vm) { editing = m }
            }
        }
    }

    editing?.let { m ->
        EditDialog(
            m = m,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null }
        )
    }
}

@Composable
private fun MacroCard(m: Macro, s: EngineState, vm: MacroViewModel, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "${m.steps.size} pasos · " + (if (m.repeat == 0) "∞" else "${m.repeat}×") + " · espera ${m.defaultWaitMs} ms",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.play(m) }, enabled = s.serviceOn && !s.playing) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Reproducir")
                }
                OutlinedButton(onClick = { vm.loadToOverlay(m) }, enabled = s.serviceOn) {
                    Text("Al panel")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("Editar") }
                TextButton(onClick = { vm.delete(m) }) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Borrar")
                }
            }
        }
    }
}

@Composable
private fun EditDialog(m: Macro, onDismiss: () -> Unit, onSave: (Macro) -> Unit) {
    var name by remember { mutableStateOf(m.name) }
    var repeat by remember { mutableStateOf(m.repeat.toString()) }
    var wait by remember { mutableStateOf(m.defaultWaitMs.toString()) }
    val steps = remember { mutableStateListOf<Step>().apply { addAll(m.steps) } }
    val numKb = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar macro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre") }, singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = repeat, onValueChange = { repeat = it.filter(Char::isDigit) },
                        label = { Text("Repetir (0=∞)") }, singleLine = true,
                        keyboardOptions = numKb, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wait, onValueChange = { wait = it.filter(Char::isDigit) },
                        label = { Text("Espera ms") }, singleLine = true,
                        keyboardOptions = numKb, modifier = Modifier.weight(1f)
                    )
                }
                Text("Espera por paso (0 = la general)", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    itemsIndexed(steps) { i, st ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "${i + 1}. ${st.type.name.lowercase()} (${st.x},${st.y})",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = st.waitMs.toString(),
                                onValueChange = { v -> steps[i] = st.copy(waitMs = v.filter(Char::isDigit).toLongOrNull() ?: 0L) },
                                singleLine = true, keyboardOptions = numKb,
                                modifier = Modifier.width(96.dp)
                            )
                            IconButton(onClick = { steps.removeAt(i) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar paso")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    m.copy(
                        name = name.ifBlank { m.name },
                        repeat = repeat.toIntOrNull() ?: 0,
                        defaultWaitMs = (wait.toLongOrNull() ?: 800L).coerceAtLeast(50L),
                        steps = steps.toList()
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
