package com.tabstudio.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AiTrackGenerator {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    data class ScalePreset(
        val powerRoots: List<Pair<Int, Int>>,
        val bassRoots: List<Pair<Int, Int>>,
        val melodyNotes: List<String>,
        val chordTones: List<List<String>>
    )

    private val scales = mapOf(
        "Em" to ScalePreset(
            powerRoots = listOf(0 to 6, 3 to 5, 3 to 6, 5 to 5),
            bassRoots  = listOf(0 to 4, 3 to 3, 3 to 4, 5 to 3),
            melodyNotes = listOf("E4", "F#4", "G4", "A4", "B4", "C5", "D5", "E5"),
            chordTones = listOf(
                listOf("E4", "G4", "B4"),
                listOf("C4", "E4", "G4"),
                listOf("G4", "B4", "D5"),
                listOf("D4", "F#4", "A4")
            )
        ),
        "Am" to ScalePreset(
            powerRoots = listOf(5 to 6, 1 to 6, 3 to 5, 3 to 6),
            bassRoots  = listOf(5 to 4, 1 to 4, 3 to 3, 3 to 4),
            melodyNotes = listOf("A4", "B4", "C5", "D5", "E5", "F5", "G5", "A5"),
            chordTones = listOf(
                listOf("A4", "C5", "E5"),
                listOf("F4", "A4", "C5"),
                listOf("C4", "E4", "G4"),
                listOf("G4", "B4", "D5")
            )
        ),
        "Dm" to ScalePreset(
            powerRoots = listOf(5 to 5, 1 to 5, 1 to 6, 3 to 5),
            bassRoots  = listOf(5 to 3, 1 to 3, 1 to 4, 3 to 3),
            melodyNotes = listOf("D4", "E4", "F4", "G4", "A4", "Bb4", "C5", "D5"),
            chordTones = listOf(
                listOf("D4", "F4", "A4"),
                listOf("Bb3", "D4", "F4"),
                listOf("F4", "A4", "C5"),
                listOf("C4", "E4", "G4")
            )
        ),
        "C" to ScalePreset(
            powerRoots = listOf(3 to 5, 3 to 6, 5 to 6, 1 to 6),
            bassRoots  = listOf(3 to 3, 3 to 4, 5 to 4, 1 to 4),
            melodyNotes = listOf("C4", "D4", "E4", "F4", "G4", "A4", "B4", "C5"),
            chordTones = listOf(
                listOf("C4", "E4", "G4"),
                listOf("G4", "B4", "D5"),
                listOf("A4", "C5", "E5"),
                listOf("F4", "A4", "C5")
            )
        ),
        "G" to ScalePreset(
            powerRoots = listOf(3 to 6, 5 to 5, 0 to 6, 3 to 5),
            bassRoots  = listOf(3 to 4, 5 to 3, 0 to 4, 3 to 3),
            melodyNotes = listOf("G4", "A4", "B4", "C5", "D5", "E5", "F#5", "G5"),
            chordTones = listOf(
                listOf("G4", "B4", "D5"),
                listOf("D4", "F#4", "A4"),
                listOf("E4", "G4", "B4"),
                listOf("C4", "E4", "G4")
            )
        )
    )

    fun generateOffline(
        instrument: InstrumentType,
        style: String,
        keySig: String,
        numBars: Int
    ): MutableList<MutableList<String>> {
        val sc = scales[keySig] ?: scales.getValue("Em")
        val bars = mutableListOf<MutableList<String>>()

        for (b in 0 until numBars) {
            val chordIdx = b % sc.chordTones.size
            val bar = when (instrument) {
                InstrumentType.DRUMS -> generateDrumBar(style, isFill = (b == numBars - 1))
                InstrumentType.BASS -> {
                    val (f, s) = sc.bassRoots[chordIdx]
                    when (style) {
                        "funk" -> mutableListOf("$f.$s.8", "r.16", "$f.$s.16", "${f + 2}.$s.8", "${f + 2}.${s - 1}.8", "$f.$s.8", "r.8", "${f + 2}.${s - 1}.4")
                        "metal" -> MutableList(8) { "$f.$s.8" }
                        else -> mutableListOf("$f.$s.4", "$f.$s.8", "$f.$s.8", "${f + 2}.$s.4", "$f.$s.4")
                    }
                }
                InstrumentType.GUITAR_RHYTHM -> {
                    val (f, s) = sc.powerRoots[chordIdx]
                    val fifth = f + 2
                    val s2 = s - 1
                    val s3 = s - 2
                    when (style) {
                        "metal" -> mutableListOf(
                            "($f.$s $fifth.$s2).8{pm}", "$f.$s.8{pm}", "$f.$s.8{pm}",
                            "($f.$s $fifth.$s2 $fifth.$s3).8", "$f.$s.8{pm}", "$f.$s.8{pm}",
                            "($f.$s $fifth.$s2).4"
                        )
                        "funk" -> mutableListOf(
                            "($f.$s $fifth.$s2).8", "r.8", "($f.$s $fifth.$s2).16",
                            "($f.$s $fifth.$s2).16", "r.8", "($f.$s $fifth.$s2).4", "r.4"
                        )
                        else -> mutableListOf(
                            "($f.$s $fifth.$s2 $fifth.$s3).4",
                            "($f.$s $fifth.$s2).8", "($f.$s $fifth.$s2).8",
                            "($f.$s $fifth.$s2 $fifth.$s3).4", "($f.$s $fifth.$s2).4"
                        )
                    }
                }
                InstrumentType.GUITAR_CLEAN -> {
                    val (f, s) = sc.powerRoots[chordIdx]
                    val s2 = (s - 1).coerceAtLeast(1)
                    val s3 = (s - 2).coerceAtLeast(1)
                    val s4 = (s - 3).coerceAtLeast(1)
                    mutableListOf(
                        "$f.$s.8", "${f + 2}.$s2.8", "${f + 2}.$s3.8", "$f.$s4.8",
                        "${f + 2}.$s3.8", "${f + 2}.$s2.8", "$f.$s4.8", "${f + 2}.$s3.8"
                    )
                }
                InstrumentType.GUITAR_LEAD -> {
                    val f = sc.powerRoots[chordIdx].first + 12
                    mutableListOf(
                        "$f.3.8", "${f + 2}.3.8{h}", "${f + 3}.2.4{v}",
                        "${f + 5}.2.8", "${f + 3}.2.8", "$f.2.4{b (0 4)}"
                    )
                }
                InstrumentType.PIANO -> {
                    val triad = sc.chordTones[chordIdx]
                    val chordToken = "(${triad.joinToString(" ")})"
                    mutableListOf("$chordToken.4", "${triad[0]}.8", "${triad[2]}.8", "$chordToken.4", "${triad[1]}.4")
                }
                InstrumentType.STRINGS -> {
                    val triad = sc.chordTones[chordIdx]
                    mutableListOf("(${triad.joinToString(" ")}).2", "(${triad[0]} ${triad[2]}).2")
                }
                InstrumentType.SAX_BRASS,
                InstrumentType.FLUTE,
                InstrumentType.SYNTH,
                InstrumentType.CHOIR -> {
                    val n0 = sc.melodyNotes[(b * 2) % sc.melodyNotes.size]
                    val n1 = sc.melodyNotes[(b * 2 + 2) % sc.melodyNotes.size]
                    val n2 = sc.melodyNotes[(b * 2 + 4) % sc.melodyNotes.size]
                    val n3 = sc.melodyNotes[(b * 2 + 1) % sc.melodyNotes.size]
                    mutableListOf("$n0.4", "$n1.8", "$n2.8", "$n3.4", "r.4")
                }
            }
            bars.add(bar)
        }
        return bars
    }

    private fun generateDrumBar(style: String, isFill: Boolean): MutableList<String> {
        if (isFill) {
            return mutableListOf(
                "(KickHit HiHatClosed).8", "HiHatClosed.8",
                "(SnareHit HiHatClosed).8", "HiHatClosed.8",
                "SnareHit.16", "SnareHit.16", "TomHigh.16", "TomHigh.16",
                "TomMedium.8", "(KickHit CrashHigh).8"
            )
        }
        return when (style) {
            "metal" -> mutableListOf(
                "(KickHit CrashHigh).8", "KickHit.8", "(SnareHit HiHatOpen).8", "KickHit.8",
                "(KickHit HiHatOpen).8", "KickHit.8", "(SnareHit HiHatOpen).8", "KickHit.8"
            )
            "jazz" -> mutableListOf(
                "(KickHit RideBell).4", "RideBell.8", "(SnareHit RideBell).8",
                "RideBell.4", "RideBell.8", "(KickHit RideBell).8"
            )
            else -> mutableListOf(
                "(KickHit HiHatClosed).8", "HiHatClosed.8",
                "(SnareHit HiHatClosed).8", "HiHatClosed.8",
                "(KickHit HiHatClosed).8", "(KickHit HiHatClosed).8",
                "(SnareHit HiHatClosed).8", "HiHatClosed.8"
            )
        }
    }

    suspend fun generateWithLLM(
        endpointUrl: String,
        apiKey: String,
        model: String,
        instrument: InstrumentType,
        style: String,
        keySig: String,
        tempo: Int,
        timeSignature: String,
        numBars: Int,
        userPrompt: String
    ): MutableList<MutableList<String>> = withContext(Dispatchers.IO) {

        val formatHint = when {
            instrument == InstrumentType.DRUMS ->
                "Usa articulaciones alphaTex: KickHit, SnareHit, HiHatClosed, HiHatOpen, CrashHigh, RideBell, TomHigh, TomMedium. Ej: (KickHit HiHatClosed).8"
            instrument.isFretted ->
                "Usa formato traste.cuerda.duracion (cuerda 1=más aguda). Acordes entre paréntesis. Ej: (0.6 2.5).4 3.5.8 r.8"
            else ->
                "Usa formato NotaOctava.duracion (C4, D#4, Bb3, etc.) o acordes (C4 E4 G4).4 y silencios r.4"
        }

        val systemPrompt = """
            Eres un compositor profesional que escribe únicamente notación alphaTex.
            Devuelve SOLO $numBars compases separados por '|', sin encabezados ni texto extra ni markdown.
            Compás: $timeSignature, Tempo: $tempo BPM, Tonalidad: $keySig, Estilo: $style, Instrumento: ${instrument.displayName}.
            $formatHint
            Asegura que cada compás sume exactamente $timeSignature.
        """.trimIndent()

        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.7)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt.ifBlank { "Crea una pista musical coherente y con groove." }))
            })
        }

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))

        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string() ?: throw IllegalStateException("Respuesta vacía del servidor")
            if (!resp.isSuccessful) throw IllegalStateException("Error HTTP ${resp.code}: $bodyStr")

            val json = JSONObject(bodyStr)
            val content = json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .replace("```", "")
                .trim()

            val parsed = content.split("|")
                .map { bar -> bar.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList() }
                .filter { it.isNotEmpty() }
                .toMutableList()

            if (parsed.isEmpty()) throw IllegalStateException("La IA no devolvió compases válidos.")
            parsed
        }
    }
}
