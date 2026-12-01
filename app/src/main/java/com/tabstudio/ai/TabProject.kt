package com.tabstudio.ai

enum class InstrumentType(
    val displayName: String,
    val midiProgram: String,
    val isFretted: Boolean,
    val tuning: String,
    val clef: String
) {
    DRUMS("Batería Completa", "percussion", false, "", "neutral"),
    BASS("Bajo Eléctrico", "33", true, "G2 D2 A1 E1", "F4"),
    GUITAR_RHYTHM("Guitarra Rítmica", "30", true, "E4 B3 G3 D3 A2 E2", "G2"),
    GUITAR_LEAD("Guitarra Solista", "30", true, "E4 B3 G3 D3 A2 E2", "G2"),
    GUITAR_CLEAN("Guitarra Limpia", "27", true, "E4 B3 G3 D3 A2 E2", "G2"),
    PIANO("Piano Acústico", "0", false, "piano", "G2"),
    STRINGS("Cuerdas / Violín", "48", false, "none", "G2"),
    SAX_BRASS("Saxo / Metales", "65", false, "none", "G2"),
    FLUTE("Flauta", "73", false, "none", "G2"),
    SYNTH("Sintetizador Lead", "80", false, "none", "G2"),
    CHOIR("Voz / Coro", "52", false, "voice", "G2")
}

data class TabTrack(
    val name: String,
    val type: InstrumentType,
    val bars: MutableList<MutableList<String>>
) {
    fun toAlphaTexBlock(timeSignature: String? = null): String {
        val sb = StringBuilder()
        sb.appendLine("""\track "${name.replace("\"", "\\\"")}"""")
        when {
            type.midiProgram == "percussion" -> {
                sb.appendLine("""\staff { score }""")
                sb.appendLine("""\instrument percussion""")
                sb.appendLine("""\clef neutral""")
                sb.appendLine("""\articulation defaults""")
            }
            type.isFretted -> {
                sb.appendLine("""\staff { score tabs }""")
                sb.appendLine("""\instrument ${type.midiProgram}""")
                sb.appendLine("""\clef ${type.clef}""")
                sb.appendLine("""\tuning (${type.tuning})""")
            }
            else -> {
                sb.appendLine("""\staff { score }""")
                sb.appendLine("""\instrument ${type.midiProgram}""")
                sb.appendLine("""\clef ${type.clef}""")
                sb.appendLine("""\tuning ${type.tuning}""")
            }
        }
        if (timeSignature != null) {
            sb.appendLine("""\ts ($timeSignature)""")
        }
        val barsText = bars.joinToString(" | ") { bar ->
            if (bar.isEmpty()) "r.1" else bar.joinToString(" ")
        }
        sb.appendLine(barsText)
        return sb.toString()
    }
}

data class TabProject(
    var title: String = "Rock Jam en Mi Menor",
    var artist: String = "TabStudio AI",
    var tempo: Int = 120,
    var timeSignature: String = "4 4",
    val tracks: MutableList<TabTrack> = mutableListOf(
        TabTrack(
            name = "Guitarra Rítmica",
            type = InstrumentType.GUITAR_RHYTHM,
            bars = mutableListOf(
                mutableListOf("(0.6 2.5 2.4).4", "(0.6 2.5).8", "(0.6 2.5).8", "(3.6 5.5 5.4).4", "(2.6 4.5).4"),
                mutableListOf("(3.5 5.4 5.3).4", "(3.5 5.4).8", "(3.5 5.4).8", "(2.5 4.4 4.3).4", "(0.6 2.5).4")
            )
        ),
        TabTrack(
            name = "Bajo Eléctrico",
            type = InstrumentType.BASS,
            bars = mutableListOf(
                mutableListOf("0.4.8", "0.4.8", "0.4.8", "2.4.8", "3.4.4", "2.4.4"),
                mutableListOf("3.3.8", "3.3.8", "3.3.8", "3.3.8", "2.3.4", "0.4.4")
            )
        ),
        TabTrack(
            name = "Batería",
            type = InstrumentType.DRUMS,
            bars = mutableListOf(
                mutableListOf("(KickHit CrashHigh).8", "HiHatClosed.8", "(SnareHit HiHatClosed).8", "HiHatClosed.8", "(KickHit HiHatClosed).8", "HiHatClosed.8", "(SnareHit HiHatClosed).8", "HiHatClosed.8"),
                mutableListOf("(KickHit HiHatClosed).8", "HiHatClosed.8", "(SnareHit HiHatClosed).8", "HiHatClosed.8", "SnareHit.8", "SnareHit.8", "(SnareHit CrashHigh).4")
            )
        )
    )
) {
    fun toAlphaTex(): String {
        val sb = StringBuilder()
        sb.appendLine("""\title "${title.replace("\"", "\\\"")}"""")
        sb.appendLine("""\artist "$artist"""")
        sb.appendLine("""\tempo $tempo""")
        sb.appendLine()

        tracks.forEachIndexed { idx, track ->
            sb.appendLine(track.toAlphaTexBlock(if (idx == 0) timeSignature else null))
        }
        return sb.toString()
    }
                      }
