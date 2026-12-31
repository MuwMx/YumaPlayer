/*
 * Ported/adapted from Mochy-Music for YumaPlayer | Modified by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import java.util.Locale

object ParametricEQParser {
    private const val NUMBER_PATTERN = """[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?"""
    private val PREAMP_REGEX = Regex(
        """Preamp:\s*($NUMBER_PATTERN)\s*dB""",
        RegexOption.IGNORE_CASE,
    )
    private val ON_OFF_REGEX = Regex("""\b(ON|OFF)\b""", RegexOption.IGNORE_CASE)
    private val FILTER_TYPE_REGEX = Regex("""\b(LSC|HSC|LPQ|HPQ|PK)\b""", RegexOption.IGNORE_CASE)

    fun parseText(text: String): ParametricEQ? {
        var preamp = 0.0
        val bands = mutableListOf<ParametricEQBand>()
        val metadata = mutableMapOf<String, String>()

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("Preamp:", ignoreCase = true) -> {
                    val match = PREAMP_REGEX.find(line)
                    preamp = match?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                }
                line.startsWith("Filter", ignoreCase = true) -> {
                    parseFilterLine(line)?.let(bands::add)
                }
                else -> {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        metadata[line.substring(0, colon).trim()] = line.substring(colon + 1).trim()
                    }
                }
            }
        }

        val eq = ParametricEQ(
            preamp = preamp,
            bands = bands,
            metadata = metadata,
        )
        return if (validate(eq).isEmpty()) eq else null
    }

    private fun parseFilterLine(line: String): ParametricEQBand? {
        val state = ON_OFF_REGEX.find(line)?.groupValues?.getOrNull(1) ?: return null
        if (!state.equals("ON", ignoreCase = true)) return null

        val filterType = parseFilterType(line) ?: return null
        val frequency = parseValue(line, "Fc", "Hz") ?: return null
        val gain = parseValue(line, "Gain", "dB") ?: when (filterType) {
            FilterType.LPQ, FilterType.HPQ -> 0.0
            else -> return null
        }
        val q = parseValue(line, "Q", null) ?: return null

        return ParametricEQBand(
            frequency = frequency,
            gain = gain,
            q = q,
            filterType = filterType,
        )
    }

    private fun parseFilterType(line: String): FilterType? {
        val raw = FILTER_TYPE_REGEX.find(line)?.groupValues?.getOrNull(1) ?: return null
        return when (raw.uppercase(Locale.US)) {
            "PK" -> FilterType.PK
            "LSC" -> FilterType.LSC
            "HSC" -> FilterType.HSC
            "LPQ" -> FilterType.LPQ
            "HPQ" -> FilterType.HPQ
            else -> null
        }
    }

    private fun parseValue(line: String, keyword: String, unit: String?): Double? {
        val unitPattern = if (unit != null) """\s*$unit\b""" else ""
        val regex = Regex(
            """\b$keyword\s+($NUMBER_PATTERN)$unitPattern""",
            RegexOption.IGNORE_CASE,
        )
        return regex.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    fun toFileFormat(eq: ParametricEQ): String = buildString {
        append("Preamp: ").append(formatNumber(eq.preamp)).append(" dB\n")
        eq.bands.forEachIndexed { index, band ->
            val state = if (band.enabled) "ON" else "OFF"
            append("Filter ").append(index + 1).append(": ").append(state).append(' ')
                .append(band.filterType.name)
                .append(" Fc ").append(formatFrequency(band.frequency)).append(" Hz")
                .append(" Gain ").append(formatNumber(band.gain)).append(" dB")
                .append(" Q ").append(String.format(Locale.US, "%.2f", band.q))
                .append('\n')
        }
    }

    fun validate(eq: ParametricEQ): List<String> {
        val errors = mutableListOf<String>()
        if (!eq.preamp.isFinite() || eq.preamp < -50.0 || eq.preamp > 50.0) {
            errors.add("Preamp value ${eq.preamp} dB is out of range (-50 to +50 dB)")
        }
        if (eq.bands.isEmpty()) {
            errors.add("EQ profile must have at least one band")
        }
        if (eq.bands.size > ParametricEQ.MAX_BANDS) {
            errors.add("EQ profile has ${eq.bands.size} bands, maximum is ${ParametricEQ.MAX_BANDS}")
        }
        eq.bands.forEachIndexed { index, band ->
            if (!band.frequency.isFinite() || band.frequency <= 0.0 || band.frequency > 100000.0) {
                errors.add("Band ${index + 1}: Frequency ${band.frequency} Hz is out of range (0, 100000]")
            }
            if (!band.gain.isFinite() || band.gain < -30.0 || band.gain > 30.0) {
                errors.add("Band ${index + 1}: Gain ${band.gain} dB is out of range (-30 to +30 dB)")
            }
            if (!band.q.isFinite() || band.q <= 0.0 || band.q > 20.0) {
                errors.add("Band ${index + 1}: Q factor ${band.q} is out of range (0, 20]")
            }
        }
        return errors
    }

    private fun formatNumber(value: Double): String =
        if (value.isFinite()) value.toString() else "0.0"

    private fun formatFrequency(value: Double): String = when {
        !value.isFinite() -> "0"
        value == value.toLong().toDouble() -> value.toLong().toString()
        else -> value.toString()
    }
}
