package com.yuma.flac

import kotlinx.serialization.Serializable

/**
 * Pure Kotlin FLAC Metadata Embedder - Ported from Zero Music flacTagger.cjs
 * Embeds Vorbis Comments (TITLE, ARTIST, ALBUM, DATE, GENRE, ISRC, LYRICS)
 * and METADATA_BLOCK_PICTURE (Front Cover) directly into native fLaC streams
 */
class FlacTagger {

    companion object {
        private const val FLAC_MAGIC = "fLaC"
        private const val BLOCK_STREAMINFO = 0
        private const val BLOCK_PADDING = 1
        private const val BLOCK_VORBIS_COMMENT = 4
        private const val BLOCK_PICTURE = 6
        private const val PICTURE_TYPE_FRONT_COVER = 3
    }

    @Serializable
    data class Tags(
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val year: Int = 0,
        val genre: String = "",
        val isrc: String = "",
        val lyrics: String = "",
    )

    /**
     * Embed metadata into a native FLAC buffer
     * Returns the modified buffer or original if not a valid FLAC
     */
    fun embedMetadata(
        flacData: ByteArray,
        tags: Tags,
        coverData: ByteArray? = null,
        coverMime: String = "image/jpeg"
    ): ByteArray {
        if (!isNativeFlac(flacData)) return flacData

        val keptBlocks = mutableListOf<FlacBlock>()
        var offset = 4 // Skip "fLaC"
        var reachedLast = false

        // Parse existing blocks
        while (offset + 4 <= flacData.size && !reachedLast) {
            val headerByte = flacData[offset].toInt()
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val blockLength = ((flacData[offset + 1].toInt() shl 16) or
                (flacData[offset + 2].toInt() shl 8) or
                flacData[offset + 3].toInt())

            val dataStart = offset + 4
            val dataEnd = dataStart + blockLength

            if (dataEnd > flacData.size) return flacData // Malformed

            val payload = flacData.copyOfRange(dataStart, dataEnd)

            // Keep STREAMINFO and other blocks except VORBIS_COMMENT, PICTURE, PADDING
            if (blockType == BLOCK_STREAMINFO ||
                (blockType != BLOCK_VORBIS_COMMENT &&
                 blockType != BLOCK_PICTURE &&
                 blockType != BLOCK_PADDING)) {
                keptBlocks.add(FlacBlock(blockType, payload))
            }

            offset = dataEnd
            reachedLast = isLast
        }

        if (!reachedLast || keptBlocks.isEmpty() || keptBlocks[0].type != BLOCK_STREAMINFO) {
            return flacData
        }

        val audioFrames = flacData.copyOfRange(offset, flacData.size)

        // Build Vorbis Comment block
        val vorbisPayload = buildVorbisComment(tags)
        if (vorbisPayload.size <= 0xFFFFFF) {
            keptBlocks.add(FlacBlock(BLOCK_VORBIS_COMMENT, vorbisPayload))
        }

        // Build Picture block (Front Cover)
        if (coverData != null && coverData.size > 100 && coverData.size < 10 * 1024 * 1024) {
            val picPayload = buildPictureBlock(coverData, coverMime)
            if (picPayload.size <= 0xFFFFFF) {
                keptBlocks.add(FlacBlock(BLOCK_PICTURE, picPayload))
            }
        }

        // Reconstruct FLAC
        val output = ByteArrayOutputStream()
        output.write(FLAC_MAGIC.toByteArray())

        for (i in keptBlocks.indices) {
            val block = keptBlocks[i]
            val isLast = i == keptBlocks.lastIndex
            output.write(buildBlockHeader(block.type, block.payload.size, isLast))
            output.write(block.payload)
        }

        output.write(audioFrames)
        return output.toByteArray()
    }

    private fun isNativeFlac(data: ByteArray): Boolean {
        return data.size > 42 && data.copyOfRange(0, 4).contentEquals(FLAC_MAGIC.toByteArray())
    }

    private data class FlacBlock(val type: Int, val payload: ByteArray)

    private fun buildBlockHeader(blockType: Int, payloadLength: Int, isLast: Boolean): ByteArray {
        val header = ByteArray(4)
        header[0] = ((if (isLast) 0x80 else 0x00) or (blockType and 0x7F)).toByte()
        header[1] = ((payloadLength shr 16) and 0xFF).toByte()
        header[2] = ((payloadLength shr 8) and 0xFF).toByte()
        header[3] = (payloadLength and 0xFF).toByte()
        return header
    }

    private fun buildVorbisComment(tags: Tags): ByteArray {
        val vendor = "Zero Music Hi-Fi Tagger".toByteArray()
        val comments = mutableListOf<ByteArray>()

        fun addComment(key: String, value: String?) {
            val clean = value?.trim() ?: return
            if (clean.isEmpty()) return
            comments.add("$key=$clean".toByteArray())
        }

        addComment("TITLE", tags.title)
        addComment("ARTIST", tags.artist)
        addComment("ALBUM", tags.album)
        addComment("ALBUMARTIST", tags.artist)
        if (tags.year > 0) addComment("DATE", tags.year.toString())
        if (tags.genre.isNotEmpty()) addComment("GENRE", tags.genre)
        if (tags.isrc.isNotEmpty()) addComment("ISRC", tags.isrc)
        if (tags.lyrics.isNotEmpty()) addComment("LYRICS", tags.lyrics)

        var totalLength = 4 + vendor.size + 4
        for (c in comments) totalLength += 4 + c.size

        val output = ByteArrayOutputStream(totalLength)
        output.writeIntLittleEndian(vendor.size)
        output.write(vendor)
        output.writeIntLittleEndian(comments.size)
        for (c in comments) {
            output.writeIntLittleEndian(c.size)
            output.write(c)
        }
        return output.toByteArray()
    }

    private fun buildPictureBlock(imageData: ByteArray, mimeType: String): ByteArray {
        val mimeBytes = mimeType.toByteArray()
        val descBytes = "Cover (front)".toByteArray()

        val totalLength = 4 + 4 + mimeBytes.size + 4 + descBytes.size + 16 + 4 + imageData.size
        val output = ByteArrayOutputStream(totalLength)

        // Picture type: 3 = Front Cover
        output.writeIntBigEndian(PICTURE_TYPE_FRONT_COVER)
        // MIME type length + data
        output.writeIntBigEndian(mimeBytes.size)
        output.write(mimeBytes)
        // Description length + data
        output.writeIntBigEndian(descBytes.size)
        output.write(descBytes)
        // Width, Height, Color depth, Indexed colors (0 = auto-detect from JPEG/PNG header)
        output.writeIntBigEndian(0)
        output.writeIntBigEndian(0)
        output.writeIntBigEndian(24)
        output.writeIntBigEndian(0)
        // Image data length + data
        output.writeIntBigEndian(imageData.size)
        output.write(imageData)

        return output.toByteArray()
    }

    // Extension functions for ByteArrayOutputStream
    private fun ByteArrayOutputStream.writeIntLittleEndian(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeIntBigEndian(value: Int) {
        write((value shr 24) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }
}