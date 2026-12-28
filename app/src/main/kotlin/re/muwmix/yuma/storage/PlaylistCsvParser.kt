/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.storage

import re.muwmix.yuma.db.entities.ArtistEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import java.io.Reader

// Names are compared without case, spaces and punctuation: "Artist Name(s)" is "artistnames".
private val TITLE_HEADERS = setOf("title", "tracktitle", "songtitle", "trackname", "songname")
private val ARTIST_HEADERS = setOf("artist", "artists", "artistname", "artistnames", "artistname1")

/**
 * Reads a playlist exported as CSV. The title and artist columns are found by their header,
 * a file without a known header is read as "title,artist,...".
 */
internal fun parsePlaylistCsv(reader: Reader): List<Song> {
    val records = readCsvRecords(reader).toList()
    val header = records.firstOrNull()?.map(::normalizeCsvHeaderCell) ?: return emptyList()

    val titleIndex = header.indexOfFirst { it in TITLE_HEADERS }
    val artistIndex = header.indexOfFirst { it in ARTIST_HEADERS }
    val hasHeader = titleIndex >= 0 && artistIndex >= 0

    return if (hasHeader) {
        records.drop(1).mapNotNull { it.toSong(titleIndex, artistIndex) }
    } else {
        records.mapNotNull { it.toSong(titleIndex = 0, artistIndex = 1) }
    }
}

private fun normalizeCsvHeaderCell(value: String): String = value.lowercase().filter(Char::isLetterOrDigit)

private fun List<String>.toSong(
    titleIndex: Int,
    artistIndex: Int,
): Song? {
    val title = getOrNull(titleIndex).orEmpty().trim().trimStart('\uFEFF')
    if (title.isBlank()) return null

    val artists =
        getOrNull(artistIndex)
            .orEmpty()
            .split(';', '|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ArtistEntity(id = "", name = it) }

    return Song(
        song = SongEntity(id = "", title = title),
        artists = artists.ifEmpty { listOf(ArtistEntity("", "")) },
    )
}
