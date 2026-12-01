@file:OptIn(
    ExperimentalContracts::class,
    ExperimentalUnsignedTypes::class,
    ExperimentalMaterial3Api::class
)

package com.tabstudio.ai

import alphaTab.AlphaTabView
import alphaTab.Settings
import alphaTab.core.ecmaScript.Uint8Array
import alphaTab.importer.ScoreLoader
import alphaTab.model.Track
import alphaTab.synth.PlayerState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.contracts.ExperimentalContracts

private val DEFAULT_ALPHATEX = """
    \title "TabStudio AI Demo"
    \subtitle "Riff de Ejemplo"
    \tempo 120
    .
    \track "Guitarra Principal"
    \instrument 27
    :8 0.6 3.6 5.6 0.6 3.6 6.6 5.6 r |
    0.6 3.6 5.6 3.6 0.6 0.6 :4 0.6 r |
""".trimIndent()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF00E5FF),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TabStudioApp()
                }
            }
        }
    }
}

@Composable
fun TabStudioApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var alphaTabView by remember { mutableStateOf<AlphaTabView?>(null) }
    var availableTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var selectedTrackIndex by remember { mutableIntStateOf(0) }
    var songTitle by remember { mutableStateOf("TabStudio AI Demo") }

    var isPlaying by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    var currentAlphaTex by remember { mutableStateOf(DEFAULT_ALPHATEX) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showEditorDialog by remember { mutableStateOf(false) }

    var apiKeyInput by remember { mutableStateOf("") }
    var promptInput by remember { mutableStateOf("Crea un riff de rock en Mi menor a 120 BPM de 4 compases para guitarra") }
    var isGenerating by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    val bytes = stream.readBytes()
                    val uint8Array = Uint8Array(bytes.asUByteArray())
                    val settings = alphaTabView?.settings ?: Settings()
                    val score = ScoreLoader.loadScoreFromBytes(uint8Array, settings)
                    val loadedTracks = score.tracks.toList()
                    if (loadedTracks.isNotEmpty()) {
                        alphaTabView?.tracks = listOf(loadedTracks[0])
                        availableTracks = loadedTracks
                        selectedTrackIndex = 0
                        songTitle = score.title.ifBlank { "Partitura cargada" }
                        Toast.makeText(context, "Cargado: $songTitle", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "El archivo no contiene pistas", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error al abrir archivo: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("TabStudio AI", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(songTitle, fontSize = 12.sp, color = Color(0xFFB0BEC5), maxLines = 1)
                    }
                },
                actions = {
                    IconButton(onClick = { filePickerLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Abrir partitura")
                    }
                    IconButton(onClick = { showEditorDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar AlphaTex")
                    }
                    IconButton(onClick = { showAiDialog = true }) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "Generar con IA",
                            tint = Color(0xFF00E5FF)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1E1E),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Selector de pistas si hay más de una
            if (availableTracks.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A1A1A))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(availableTracks) { index, track ->
                        FilterChip(
                            selected = index == selectedTrackIndex,
                            onClick = {
                                selectedTrackIndex = index
                                alphaTabView?.tracks = listOf(track)
                            },
                            label = {
                                Text(track.name.ifBlank { "Pista ${index + 1}" })
                            }
                        )
                    }
                }
            }

            // Visor de tablatura AlphaTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.White)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        AlphaTabView(ctx, null).apply {
                            alphaTabView = this
                            settings.player.enablePlayer = true
                            settings.player.enableCursor = true
                            settings.player.enableUserInteraction = true
                            api.updateSettings()

                            api.scoreLoaded.on { score ->
                                val loadedTracks = score.tracks.toList()
                                val title = score.title.ifBlank { "TabStudio AI" }
                                mainHandler.post {
                                    availableTracks = loadedTracks
                                    selectedTrackIndex = 0
                                    songTitle = title
                                }
                            }

                            api.playerStateChanged.on { args ->
                                val playing = (args.state == PlayerState.Playing)
                                mainHandler.post {
                                    isPlaying = playing
                                }
                            }

                            api.isLooping = isLooping
                            api.playbackSpeed = playbackSpeed.toDouble()
                            api.tex(currentAlphaTex)
                        }
                    }
                )
            }

            // Barra inferior de controles de reproducción
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E1E))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { alphaTabView?.api?.playPause() },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir"
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPlaying) "Pausa" else "Play")
                }

                OutlinedButton(
                    onClick = { alphaTabView?.api?.stop() },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Detener")
                }

                IconButton(
                    onClick = {
                        isLooping = !isLooping
                        alphaTabView?.api?.isLooping = isLooping
                    }
                ) {
                    Icon(
                        Icons.Default.Repeat,
                        contentDescription = "Bucle",
                        tint = if (isLooping) Color(0xFF00E5FF) else Color.Gray
                    )
                }

                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f)
                speeds.forEach { speed ->
                    FilterChip(
                        selected = playbackSpeed == speed,
                        onClick = {
                            playbackSpeed = speed
                            alphaTabView?.api?.playbackSpeed = speed.toDouble()
                        },
                        label = { Text("${speed}x") }
                    )
                }
            }
        }
    }

    // Diálogo generador con IA (Gemini)
    if (showAiDialog) {
        AlertDialog(
            onDismissRequest = { if (!isGenerating) showAiDialog = false },
            title = { Text("Generar Tablatura con IA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("Gemini API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        label = { Text("¿Qué quieres componer?") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isGenerating) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isGenerating && apiKeyInput.isNotBlank() && promptInput.isNotBlank(),
                    onClick = {
                        isGenerating = true
                        scope.launch {
                            try {
                                val generated = callGeminiApi(apiKeyInput.trim(), promptInput.trim())
                                currentAlphaTex = generated
                                alphaTabView?.api?.tex(generated)
                                showAiDialog = false
                                Toast.makeText(context, "Tablatura generada", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Error IA: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isGenerating = false
                            }
                        }
                    }
                ) {
                    Text(if (isGenerating) "Generando..." else "Generar")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isGenerating,
                    onClick = { showAiDialog = false }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo editor manual de AlphaTex
    if (showEditorDialog) {
        var draftTex by remember(currentAlphaTex) { mutableStateOf(currentAlphaTex) }
        AlertDialog(
            onDismissRequest = { showEditorDialog = false },
            title = { Text("Editor AlphaTex") },
            text = {
                OutlinedTextField(
                    value = draftTex,
                    onValueChange = { draftTex = it },
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        currentAlphaTex = draftTex
                        alphaTabView?.api?.tex(draftTex)
                        showEditorDialog = false
                    }
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditorDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

private val geminiHttpClient = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()

suspend fun callGeminiApi(apiKey: String, userPrompt: String): String = withContext(Dispatchers.IO) {
    val systemInstructions = """
        Eres un experto compositor de guitarra y sintaxis alphaTex de alphaTab.
        Devuelve ÚNICAMENTE código alphaTex válido, sin explicaciones ni bloques markdown.
        Usa el formato: \title "..." \tempo 120 . \track "Guitar" \instrument 27 :8 traste.cuerda ... |
    """.trimIndent()

    val requestJson = JSONObject().apply {
        put("contents", JSONArray().apply {
            put(JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply {
                        put("text", "$systemInstructions\n\nPetición: $userPrompt")
                    })
                })
            })
        })
    }

    val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
    val body = requestJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    val request = Request.Builder()
        .url(url)
        .post(body)
        .build()

    geminiHttpClient.newCall(request).execute().use { response ->
        val rawBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}: $rawBody")
        }
        val root = JSONObject(rawBody)
        val text = root
            .getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")

        text.lines()
            .filterNot { it.trim().startsWith("```") }
            .joinToString("\n")
            .trim()
    }
}
