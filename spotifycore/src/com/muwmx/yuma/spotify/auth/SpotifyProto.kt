// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import java.io.ByteArrayOutputStream

internal fun proto(block: ProtoWriter.() -> Unit): ByteArray =
    ProtoWriter().apply(block).toByteArray()

internal class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun writeBytes(field: Int, value: ByteArray) {
        writeTag(field, WIRE_LENGTH_DELIMITED)
        writeVarint(value.size.toLong())
        out.write(value)
    }

    fun writeString(field: Int, value: String) {
        writeBytes(field, value.encodeToByteArray())
    }

    fun writeInt32(field: Int, value: Int) {
        writeTag(field, WIRE_VARINT)
        writeVarint(value.toLong())
    }

    fun writeInt64(field: Int, value: Long) {
        writeTag(field, WIRE_VARINT)
        writeVarint(value)
    }

    fun writeUInt32(field: Int, value: Int) {
        writeTag(field, WIRE_VARINT)
        writeVarint(value.toLong() and 0xFFFFFFFFL)
    }

    fun writeEnum(field: Int, value: Int) {
        writeInt32(field, value)
    }

    fun writeBool(field: Int, value: Boolean) {
        writeInt32(field, if (value) 1 else 0)
    }

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun writeTag(field: Int, wireType: Int) {
        writeVarint(((field shl 3) or wireType).toLong() and 0xFFFFFFFFL)
    }

    private fun writeVarint(raw: Long) {
        var value = raw
        while (true) {
            if ((value and 0x7FL.inv()) == 0L) {
                out.write(value.toInt())
                return
            }
            out.write((value.toInt() and 0x7F) or 0x80)
            value = value ushr 7
        }
    }

    private companion object {
        const val WIRE_VARINT = 0
        const val WIRE_LENGTH_DELIMITED = 2
    }
}

internal class SpotifyProto(bytes: ByteArray) {
    private val delimited = mutableMapOf<Int, MutableList<ByteArray>>()
    private val varints = mutableMapOf<Int, Long>()

    init {
        var pos = 0
        while (pos < bytes.size) {
            val (tag, nextPos) = readVarint(bytes, pos)
            pos = nextPos
            val field = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (wireType) {
                0 -> {
                    val (value, afterVarint) = readVarint(bytes, pos)
                    pos = afterVarint
                    varints[field] = value
                }
                1 -> {
                    require(pos + 8 <= bytes.size) { "Truncated fixed64 field $field" }
                    pos += 8
                }
                2 -> {
                    val (lengthLong, afterLen) = readVarint(bytes, pos)
                    val length = lengthLong.toInt()
                    require(length >= 0 && afterLen + length <= bytes.size) {
                        "Invalid length-delimited field $field"
                    }
                    delimited.getOrPut(field, ::mutableListOf).add(
                        bytes.copyOfRange(afterLen, afterLen + length),
                    )
                    pos = afterLen + length
                }
                5 -> {
                    require(pos + 4 <= bytes.size) { "Truncated fixed32 field $field" }
                    pos += 4
                }
                else -> throw IllegalArgumentException("Unsupported protobuf wire type $wireType")
            }
        }
    }

    fun bytes(field: Int): ByteArray? = delimited[field]?.lastOrNull()

    fun text(field: Int): String? = bytes(field)?.decodeToString()

    fun texts(field: Int): List<String> = delimited[field].orEmpty().map { it.decodeToString() }

    fun number(field: Int): Int? = varints[field]?.toInt()

    fun sint32(field: Int): Int? = varints[field]?.toInt()?.let { (it ushr 1) xor -(it and 1) }

    fun long(field: Int): Long? = varints[field]

    fun message(field: Int): SpotifyProto? = bytes(field)?.let(::SpotifyProto)

    fun messages(field: Int): List<SpotifyProto> = delimited[field].orEmpty().map(::SpotifyProto)

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int> {
        var pos = start
        var shift = 0
        var result = 0L
        while (pos < bytes.size && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) {
                return result to pos
            }
            shift += 7
        }
        throw IllegalArgumentException("Malformed protobuf varint")
    }
}
