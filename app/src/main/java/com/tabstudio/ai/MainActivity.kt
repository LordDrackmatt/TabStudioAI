package com.tabstudio.ai

import alphaTab.AlphaTabView
import alphaTab.core.ecmaScript.Uint8Array
import alphaTab.exporter.AlphaTexExporter
import alphaTab.exporter.Gp7Exporter
import alphaTab.importer.ScoreLoader
import alphaTab.io.ByteBuffer
import alphaTab.model.Score
import alphaTab.model.Track
import alphaTab.synth.PlayerState
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TabStudioAndroidApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalUnsignedTypes::class)
@Composable
fun TabStudioAndroidApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var project by remember { mutableStateOf(TabProject()) }
    var activeTrackIdx by remember { mutableIntStateOf(0) }
    var isExternalGP by remember { mutableStateOf(false) }
    var externalAlphaTex by remember { mutableStateOf("") }

    var currentDuration by remember { mutableStateOf("4") }
    var activeTech by remember { mutableStateOf<String?>(null) }
    var bottomTab by remember { mutableIntStateOf(0) }

    var isPlaying by remember { mutableStateOf(false) }
    var isPlayerReady by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var isMetronome by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1.0f) }

    var loadedScore by remember { mutableStateOf<Score?>(null) }
    var alphaTabViewRef by remember { mutableStateOf<AlphaTabView?>(null) }
    var showAiDialog by remember { mutableStateOf(false) }

    fun reloadProjectView() {
        val view = alphaTabViewRef ?: return
        val tex = if (isExternalGP) externalAlphaTex else project.toAlphaTex()
        view.api.tex(tex, null)
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null || alphaTabViewRef == null) return@rememberLauncherForActivityResult
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toByteArray()
            } ?: return@rememberLauncherForActivityResult

            val view = alphaTabViewRef!!
            val score = ScoreLoader.loadScoreFromBytes(Uint8Array(bytes.asUByteArray()), view.settings)
            isExternalGP = true
            externalAlphaTex = ""
            activeTrackIdx = 0
            loadedScore = score
            view.tracks = arrayListOf(score.tracks[0])
            Toast.makeText(context, "Cargado: ${score.title}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error abriendo archivo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val saveGpLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val score = alphaTabViewRef?.api?.score ?: loadedScore ?: return@rememberLauncherForActivityResult
        val settings = alphaTabViewRef?.settings ?: return@rememberLauncherForActivityResult
        try {
            val exporter = Gp7Exporter()
            val u8 = exporter.export(score, settings)
            val readable = ByteBuffer.fromBuffer(u8)
            val outBytes = ByteArrayOutputStream()
            while (readable.position < readable.length) {
                outBytes.write(readable.readByte().toInt())
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(outBytes.toByteArray())
            }
            Toast.makeText(context, "Archivo .gp exportado correctamente", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error exportando .gp: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(Color(0xFF16181C))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🎸 TabStudio AI", fontWeight = FontWeight.Bold, color = Color(0xFFE67E22), fontSize = 15.sp)

                    FilledTonalButton(onClick = { openFileLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir .GP")
                    }

                    Button(
                        onClick = {
                            val title = alphaTabViewRef?.api?.score?.title?.ifBlank { "TabStudio" } ?: "TabStudio"
                            saveGpLauncher.launch("$title.gp")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar .GP")
                    }

                    IconButton(
                        enabled = isPlayerReady,
                        onClick = { alphaTabViewRef?.api?.playPause() }
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = if (isPlayerReady) Color(0xFF22C55E) else Color.Gray
                        )
                    }

                    IconButton(
                        enabled = isPlayerReady,
                        onClick = { alphaTabViewRef?.api?.stop() }
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop")
                    }

                    FilterChip(
                        selected = isLooping,
                        onClick = {
                            isLooping = !isLooping
                            alphaTabViewRef?.api?.isLooping = isLooping
                        },
                        label = { Text("Loop") }
                    )

                    FilterChip(
                        selected = isMetronome,
                        onClick = {
                            isMetronome = !isMetronome
                            alphaTabViewRef?.api?.metronomeVolume = if (isMetronome) 1.0 else 0.0
                        },
                        label = { Text("Click") }
                    )

                    FilterChip(
                        selected = false,
                        onClick = {
                            speed = when (speed) {
                                1.0f -> 0.75f
                                0.75f -> 0.5f
                                0.5f -> 1.25f
                                else -> 1.0f
                            }
                            alphaTabViewRef?.api?.playbackSpeed = speed.toDouble()
                        },
                        label = { Text("${speed}x") }
                    )

                    Button(
                        onClick = { showAiDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pista IA")
                    }
                }

                val score = loadedScore
                if (score != null && score.tracks.length.toInt() > 0) {
                    val trackCount = score.tracks.length.toInt()
                    ScrollableTabRow(
                        selectedTabIndex = activeTrackIdx.coerceIn(0, (trackCount - 1).coerceAtLeast(0)),
                        containerColor = Color(0xFF1F2229),
                        edgePadding = 8.dp
                    ) {
                        for (i in 0 until trackCount) {
                            val track = score.tracks[i]
                            Tab(
                                selected = activeTrackIdx == i,
                                onClick = {
                                    activeTrackIdx = i
                                    alphaTabViewRef?.tracks = arrayListOf(track)
                                },
                                text = { Text("${i + 1}. ${track.name}") }
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.White)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        AlphaTabView(ctx).apply {
                            alphaTabViewRef = this

                            api.scoreLoaded.on { score ->
                                loadedScore = score
                                val count = score.tracks.length.toInt()
                                if (count > 0) {
                                    val safeIdx = activeTrackIdx.coerceIn(0, count - 1)
                                    tracks = arrayListOf(score.tracks[safeIdx])
                                }
                            }

                            api.playerReady.on {
                                isPlayerReady = true
                            }

                            api.playerStateChanged.on { args ->
                                isPlaying = (args.state == PlayerState.Playing)
                            }

                            api.tex(project.toAlphaTex(), null)
                        }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .background(Color(0xFF1B1D22))
            ) {
                TabRow(selectedTabIndex = bottomTab, containerColor = Color(0xFF24272E)) {
                    Tab(selected = bottomTab == 0, onClick = { bottomTab = 0 }, text = { Text("🎸 Mástil") })
                    Tab(selected = bottomTab == 1, onClick = { bottomTab = 1 }, text = { Text("🎼 Paleta GP") })
                    Tab(selected = bottomTab == 2, onClick = { bottomTab = 2 }, text = { Text("🎚️ Mezclador") })
                }

                when (bottomTab) {
                    0 -> TouchFretboard(
                        onFretTap = { fret, stringNum ->
                            if (isExternalGP) {
                                Toast.makeText(context, "Usa 'Pista IA' para añadir pistas al archivo cargado.", Toast.LENGTH_SHORT).show()
                                return@TouchFretboard
                            }
                            val track = project.tracks.getOrNull(activeTrackIdx) ?: return@TouchFretboard
                            if (!track.type.isFretted) {
                                Toast.makeText(context, "La pista activa no es de cuerda pulsada.", Toast.LENGTH_SHORT).show()
                                return@TouchFretboard
                            }
                            val tech = activeTech?.let { "{$it}" } ?: ""
                            track.bars.last().add("$fret.$stringNum.$currentDuration$tech")
                            reloadProjectView()
                        }
                    )

                    1 -> GuitarProPalette(
                        currentDuration = currentDuration,
                        activeTech = activeTech,
                        onSelectDuration = { currentDuration = it },
                        onToggleTech = { activeTech = if (activeTech == it) null else it },
                        onInsertRest = {
                            if (!isExternalGP) {
                                project.tracks.getOrNull(activeTrackIdx)?.bars?.last()?.add("r.$currentDuration")
                                reloadProjectView()
                            }
                        },
                        onAddBar = {
                            if (!isExternalGP) {
                                project.tracks.forEach { it.bars.add(mutableListOf()) }
                                reloadProjectView()
                            }
                        },
                        onUndo = {
                            if (!isExternalGP) {
                                val track = project.tracks.getOrNull(activeTrackIdx)
                                if (track != null) {
                                    val lastBar = track.bars.last()
                                    if (lastBar.isNotEmpty()) lastBar.removeAt(lastBar.lastIndex)
                                    else if (track.bars.size > 1) track.bars.removeAt(track.bars.lastIndex)
                                    reloadProjectView()
                                }
                            }
                        }
                    )

                    2 -> TrackMixerList(
                        score = loadedScore,
                        onMute = { track, muted ->
                            val list = alphaTab.collections.List<Track>(track)
                            alphaTabViewRef?.api?.changeTrackMute(list, muted)
                        },
                        onSolo = { track, solo ->
                            val list = alphaTab.collections.List<Track>(track)
                            alphaTabViewRef?.api?.changeTrackSolo(list, solo)
                        },
                        onVolume = { track, vol ->
                            val list = alphaTab.collections.List<Track>(track)
                            alphaTabViewRef?.api?.changeTrackVolume(list, vol.toDouble())
                        }
                    )
                }
            }
        }
    }

    if (showAiDialog) {
        AiTrackDialog(
            onDismiss = { showAiDialog = false },
            onGenerate = { inst, style, key, bars, useLlm, endpoint, apiKey, model, prompt ->
                scope.launch {
                    try {
                        val generatedBars = if (!useLlm) {
                            AiTrackGenerator.generateOffline(inst, style, key, bars)
                        } else {
                            AiTrackGenerator.generateWithLLM(
                                endpointUrl = endpoint,
                                apiKey = apiKey,
                                model = model,
                                instrument = inst,
                                style = style,
                                keySig = key,
                                tempo = project.tempo,
                                timeSignature = project.timeSignature,
                                numBars = bars,
                                userPrompt = prompt
                            )
                        }

                        val newTrack = TabTrack(
                            name = "${inst.displayName} (IA)",
                            type = inst,
                            bars = generatedBars
                        )

                        if (isExternalGP && alphaTabViewRef?.api?.score != null) {
                            val texExporter = AlphaTexExporter()
                            val baseTex = externalAlphaTex.ifBlank {
                                texExporter.exportToString(alphaTabViewRef!!.api.score!!, alphaTabViewRef!!.settings)
                            }
                            externalAlphaTex = "$baseTex\n\n${newTrack.toAlphaTexBlock()}"
                            activeTrackIdx = loadedScore?.tracks?.length?.toInt() ?: 1
                        } else {
                            project.tracks.add(newTrack)
                            activeTrackIdx = project.tracks.lastIndex
                        }

                        reloadProjectView()
                        showAiDialog = false
                        Toast.makeText(context, "✨ Pista generada: ${newTrack.name}", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Error IA: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
fun TouchFretboard(onFretTap: (fret: Int, stringNum: Int) -> Unit) {
    val stringNames = listOf("e", "B", "G", "D", "A", "E")
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(scroll)
            .padding(6.dp),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        for (s in 1..6) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(26.dp)
                        .background(Color(0xFF1C1917)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringNames[s - 1], color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                for (f in 0..15) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(26.dp)
                            .background(Color(0xFF2C2118))
                            .border(0.5.dp, Color(0xFF57534E))
                            .clickable { onFretTap(f, s) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(f.toString(), color = Color(0xFFD6D3D1), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun GuitarProPalette(
    currentDuration: String,
    activeTech: String?,
    onSelectDuration: (String) -> Unit,
    onToggleTech: (String) -> Unit,
    onInsertRest: () -> Unit,
    onAddBar: () -> Unit,
    onUndo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Duración", fontSize = 11.sp, color = Color.Gray)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("1" to "1", "2" to "2", "4" to "4", "8" to "8", "16" to "16").forEach { (dur, label) ->
                FilterChip(selected = currentDuration == dur, onClick = { onSelectDuration(dur) }, label = { Text(label) })
            }
            OutlinedButton(onClick = onInsertRest) { Text("Silencio") }
        }
        Text("Técnicas Guitar Pro", fontSize = 11.sp, color = Color.Gray)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("v" to "Vibrato", "h" to "H.O/P.O", "sl" to "Slide", "pm" to "Palm Mute", "b (0 4)" to "Bend", "g" to "Ghost").forEach { (code, name) ->
                FilterChip(selected = activeTech == code, onClick = { onToggleTech(code) }, label = { Text(name) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onAddBar) { Text("+ Compás") }
            FilledTonalButton(onClick = onUndo) { Text("↩ Deshacer") }
        }
    }
}

@Composable
fun TrackMixerList(
    score: Score?,
    onMute: (Track, Boolean) -> Unit,
    onSolo: (Track, Boolean) -> Unit,
    onVolume: (Track, Float) -> Unit
) {
    if (score == null) return
    val count = score.tracks.length.toInt()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed((0 until count).toList()) { idx, _ ->
            val track = score.tracks[idx]
            var muted by remember(track) { mutableStateOf(false) }
            var solo by remember(track) { mutableStateOf(false) }
            var vol by remember(track) { mutableFloatStateOf(1f) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF24272E), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("${idx + 1}. ${track.name}", modifier = Modifier.weight(1f), fontSize = 12.sp)
                FilterChip(selected = muted, onClick = { muted = !muted; onMute(track, muted) }, label = { Text("M") })
                FilterChip(selected = solo, onClick = { solo = !solo; onSolo(track, solo) }, label = { Text("S") })
                Slider(value = vol, onValueChange = { vol = it; onVolume(track, it) }, valueRange = 0f..2f, modifier = Modifier.width(100.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiTrackDialog(
    onDismiss: () -> Unit,
    onGenerate: (
        InstrumentType, String, String, Int,
        Boolean, String, String, String, String
    ) -> Unit
) {
    var selectedInst by remember { mutableStateOf(InstrumentType.DRUMS) }
    var style by remember { mutableStateOf("rock") }
    var keySig by remember { mutableStateOf("Em") }
    var barsText by remember { mutableStateOf("4") }
    var useLlm by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf("https://api.openai.com/v1/chat/completions") }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gpt-4o-mini") }
    var prompt by remember { mutableStateOf("") }
    var instExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("✨ Generar Pista con IA") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(expanded = instExpanded, onExpandedChange = { instExpanded = it }) {
                    OutlinedTextField(
                        value = selectedInst.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Instrumento") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = instExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = instExpanded, onDismissRequest = { instExpanded = false }) {
                        InstrumentType.entries.forEach { inst ->
                            DropdownMenuItem(
                                text = { Text(inst.displayName) },
                                onClick = { selectedInst = inst; instExpanded = false }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = style, onValueChange = { style = it }, label = { Text("Estilo") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = keySig, onValueChange = { keySig = it }, label = { Text("Tono") }, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(value = barsText, onValueChange = { barsText = it }, label = { Text("Compases") }, modifier = Modifier.weight(0.8f))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = useLlm, onCheckedChange = { useLlm = it })
                    Spacer(Modifier.width(8.dp))
                    Text(if (useLlm) "Usar API LLM (OpenAI/Ollama)" else "Motor Offline (Sin API)")
                }

                if (useLlm) {
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Modelo") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Instrucción musical") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onGenerate(
                    selectedInst, style.lowercase(), keySig,
                    barsText.toIntOrNull()?.coerceIn(1, 16) ?: 4,
                    useLlm, endpoint, apiKey, model, prompt
                )
            }) {
                Text("Generar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
