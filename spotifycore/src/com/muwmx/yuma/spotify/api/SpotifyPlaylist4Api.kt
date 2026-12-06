// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.Spotify.PlaylistItemRef
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifyLibraryApi
import moe.rukamori.archivetune.spotify.auth.SpotifyAndroidIdentity
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.auth.proto
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistOwner
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object SpotifyPlaylist4Api {
    private const val SPCLIENT_BASE = "https://spclient.wg.spotify.com/"
    private const val ROW_PAGE = 500
    private const val ROOTLIST_PAGE = 300
    private const val ADD_CHUNK = 100

    private const val OP_ADD = 2
    private const val OP_REM = 3
    private const val OP_UPDATE_LIST_ATTRIBUTES = 6

    private val protoClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(30, TimeUnit.SECONDS)
                    writeTimeout(15, TimeUnit.SECONDS)
                }
            }
            expectSuccess = false
        }
    }

    internal class PlaylistRow(
        val index: Int,
        val uri: String,
        val itemId: ByteArray?,
    )

    private class RootEntry(
        val index: Int,
        val revision: ByteArray?,
        val uri: String,
    )

    suspend fun createPlaylist(
        name: String,
        description: String? = null,
        isPublic: Boolean = false,
    ): Result<SpotifyPlaylist> =
        runCatching {
            val clean = name.trim()
            require(clean.isNotEmpty() && clean.length <= 100) { "Playlist name must be between 1 and 100 characters" }
            val username = requireUsername()
            val reply =
                SpotifyProto(
                    postProto(
                        path = "playlist/v2/playlist",
                        body = createPlaylistRequest(clean, description),
                    ),
                )
            val uri =
                reply.text(1)?.takeIf { it.startsWith("spotify:playlist:") }
                    ?: throw Spotify.SpotifyException(502, "Spotify did not return the created playlist URI")
            val playlistId = normalizePlaylistId(uri)

            retryOnConflict {
                val rootRev = rootRevision(username)
                postChanges(
                    path = rootlistPath(username),
                    changes =
                        listChanges(
                            revision = rootRev,
                            ops = listOf(addOp(listOf(uri), first = true, public = isPublic)),
                            username = username,
                        ),
                )
            }

            SpotifyPlaylist(
                id = playlistId,
                name = clean,
                description = description,
                public = isPublic,
                owner = SpotifyPlaylistOwner(id = username),
            )
        }

    suspend fun renamePlaylist(
        playlistId: String,
        newName: String,
    ): Result<Unit> =
        editPlaylistAttributes(
            playlistId = playlistId,
            newName = newName,
            newDescription = null,
        )

    suspend fun editPlaylistAttributes(
        playlistId: String,
        newName: String? = null,
        newDescription: String? = null,
    ): Result<Unit> =
        runCatching {
            val cleanName = newName?.trim()
            if (cleanName != null) {
                require(cleanName.isNotEmpty() && cleanName.length <= 100) { "Playlist name must be between 1 and 100 characters" }
            }
            if (cleanName == null && newDescription == null) return@runCatching
            val attrs =
                proto {
                    if (cleanName != null) writeString(1, cleanName)
                    if (newDescription != null) writeString(2, newDescription)
                }
            changePlaylist(playlistId, listOf(updateListAttributesOp(attrs)))
        }

    suspend fun addTracksToPlaylist(
        playlistId: String,
        trackUris: List<String>,
    ): Result<Unit> =
        runCatching {
            val normalized = trackUris.mapNotNull(::normalizeEntryUri)
            if (normalized.isEmpty()) return@runCatching
            normalized.chunked(ADD_CHUNK).forEach { chunk ->
                changePlaylist(playlistId, listOf(addOp(chunk)))
            }
        }

    suspend fun removeTrackFromPlaylist(
        playlistId: String,
        trackUri: String,
        occurrence: Int = 0,
    ): Result<Unit> =
        runCatching {
            val target =
                normalizeEntryUri(trackUri)
                    ?: throw Spotify.SpotifyException(400, "Unsupported track URI: $trackUri")
            val username = requireUsername()
            retryOnConflict {
                val (revision, rows) = readRows(playlistId)
                val row =
                    rows.filter { it.uri == target }.getOrNull(occurrence)
                        ?: throw Spotify.SpotifyException(404, "Track is no longer in the playlist")
                postChanges(
                    path = playlistPath(playlistId),
                    changes = listChanges(revision, listOf(removeOp(row)), username),
                )
            }
        }

    suspend fun removeTracksFromPlaylist(
        playlistId: String,
        items: List<PlaylistItemRef>,
    ): Result<Unit> =
        runCatching {
            if (items.isEmpty()) return@runCatching
            val username = requireUsername()
            retryOnConflict {
                val (revision, rows) = readRows(playlistId)
                val remaining = rows.toMutableList()
                val ops = ArrayList<ByteArray>(items.size)
                items.forEach { ref ->
                    val targetUri = normalizeEntryUri(ref.uri) ?: return@forEach
                    val matchIndex = remaining.indexOfFirst { it.uri == targetUri }
                    if (matchIndex >= 0) {
                        val row = remaining.removeAt(matchIndex)
                        ops += removeOp(row)
                    }
                }
                if (ops.isNotEmpty()) {
                    postChanges(
                        path = playlistPath(playlistId),
                        changes = listChanges(revision, ops, username),
                    )
                }
            }
        }

    suspend fun unfollowPlaylist(playlistId: String): Result<Unit> =
        runCatching {
            val username = requireUsername()
            val targetUri = playlistUri(playlistId)
            retryOnConflict {
                val entry = rootEntry(username, targetUri) ?: return@retryOnConflict
                postChanges(
                    path = rootlistPath(username),
                    changes =
                        listChanges(
                            revision = entry.revision,
                            ops = listOf(removeOp(PlaylistRow(entry.index, entry.uri, null))),
                            username = username,
                        ),
                )
            }
        }

    private suspend fun changePlaylist(
        playlistId: String,
        ops: List<ByteArray>,
    ) {
        val username = requireUsername()
        retryOnConflict {
            val revision = head(playlistId).bytes(1)
            postChanges(
                path = playlistPath(playlistId),
                changes = listChanges(revision, ops, username),
            )
        }
    }

    private suspend fun head(playlistId: String): SpotifyProto =
        SpotifyProto(
            getProto("${playlistPath(playlistId)}?from=0&length=0&decorate=revision,length,owner"),
        )

    private suspend fun rootRevision(username: String): ByteArray? =
        SpotifyProto(
            getProto("${rootlistPath(username)}?decorate=revision&from=0&length=0"),
        ).bytes(1)

    private suspend fun rootEntry(
        username: String,
        targetUri: String,
    ): RootEntry? {
        var offset = 0
        while (true) {
            val response =
                SpotifyProto(
                    getProto("${rootlistPath(username)}?decorate=revision,length&from=$offset&length=$ROOTLIST_PAGE"),
                )
            val contents = response.message(5) ?: return null
            val items = contents.messages(3)
            val start = contents.number(1) ?: offset
            items.withIndex().firstOrNull { (_, entry) -> entry.text(1) == targetUri }?.let { (index, row) ->
                return RootEntry(
                    index = start + index,
                    revision = response.bytes(1),
                    uri = checkNotNull(row.text(1)),
                )
            }
            val total = response.number(2) ?: 0
            if (items.isEmpty() || (contents.number(2) != 1 && start + items.size >= total)) return null
            offset = start + items.size
        }
    }

    private suspend fun readRows(playlistId: String): Pair<ByteArray?, List<PlaylistRow>> {
        val result = ArrayList<PlaylistRow>()
        var revision: ByteArray? = null
        while (true) {
            val page =
                SpotifyProto(
                    getProto("${playlistPath(playlistId)}?from=${result.size}&length=$ROW_PAGE&decorate=revision,length"),
                )
            val pageRevision = page.bytes(1)
            if (revision != null && pageRevision != null && !revision.contentEquals(pageRevision)) {
                result.clear()
            }
            revision = pageRevision ?: revision
            val items = decodePlaylistRows(page, result.size)
            result += items
            if (items.isEmpty() || result.size >= (page.number(2) ?: result.size)) {
                return revision to result
            }
        }
    }

    private suspend fun postChanges(
        path: String,
        changes: ByteArray,
    ): SpotifyProto = SpotifyProto(postProto("$path/changes", changes))

    private suspend fun <T> retryOnConflict(block: suspend () -> T): T =
        try {
            block()
        } catch (e: Spotify.SpotifyException) {
            if (e.statusCode != 409) throw e
            block()
        }

    private suspend fun requireUsername(): String {
        SpotifyGraphqlClient.username?.takeIf { it.isNotBlank() }?.let { return it }
        val resolved =
            SpotifyLibraryApi.me().getOrNull()?.id?.takeIf { it.isNotBlank() }
                ?: throw Spotify.SpotifyException(401, "Spotify username unavailable")
        SpotifyGraphqlClient.username = resolved
        return resolved
    }

    private suspend fun getProto(pathWithQuery: String): ByteArray =
        withContext(Dispatchers.IO) {
            val token = SpotifyGqlExecutor.requireToken(pathWithQuery, "PLAYLIST4_GET")
            val clientToken = SpotifyGqlExecutor.resolveClientToken()
            val response: HttpResponse =
                protoClient.get("$SPCLIENT_BASE$pathWithQuery") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    clientToken?.let { header("client-token", it) }
                    header(HttpHeaders.UserAgent, SpotifyGqlExecutor.resolveUserAgent())
                    header("App-Platform", SpotifyAndroidIdentity.PLATFORM)
                    header("Spotify-App-Version", SpotifyAndroidIdentity.CLIENT_VERSION)
                    header("X-Client-Id", SpotifyAndroidIdentity.CLIENT_ID)
                    header(HttpHeaders.Accept, "application/protobuf")
                    header(HttpHeaders.AcceptLanguage, Locale.getDefault().toLanguageTag())
                }
            checkProtoResponse(response, "GET", pathWithQuery)
            response.body()
        }

    private suspend fun postProto(
        path: String,
        body: ByteArray,
    ): ByteArray =
        withContext(Dispatchers.IO) {
            val token = SpotifyGqlExecutor.requireToken(path, "PLAYLIST4_POST")
            val clientToken = SpotifyGqlExecutor.resolveClientToken()
            val response: HttpResponse =
                protoClient.post("$SPCLIENT_BASE$path") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    clientToken?.let { header("client-token", it) }
                    header(HttpHeaders.UserAgent, SpotifyGqlExecutor.resolveUserAgent())
                    header("App-Platform", SpotifyAndroidIdentity.PLATFORM)
                    header("Spotify-App-Version", SpotifyAndroidIdentity.CLIENT_VERSION)
                    header("X-Client-Id", SpotifyAndroidIdentity.CLIENT_ID)
                    header(HttpHeaders.Accept, "application/protobuf")
                    header(HttpHeaders.AcceptLanguage, Locale.getDefault().toLanguageTag())
                    setBody(ByteArrayContent(body, ContentType("application", "protobuf")))
                }
            checkProtoResponse(response, "POST", path)
            response.body()
        }

    private suspend fun checkProtoResponse(
        response: HttpResponse,
        method: String,
        path: String,
    ) {
        if (response.status == HttpStatusCode.Unauthorized) {
            throw Spotify.SpotifyException(401, "Token expired or invalid")
        }
        if (response.status.value !in 200..299) {
            val bodyText = SpotifyGqlExecutor.parseErrorResponseBody(response)
            SpotifyGraphqlClient.log("E", "Playlist4 $method $path FAILED: ${response.status.value} — ${bodyText.take(200)}")
            throw Spotify.SpotifyException(response.status.value, "Spotify Playlist4 error ${response.status.value}: $bodyText")
        }
    }

    private fun playlistPath(idOrUri: String): String = "playlist/v2/playlist/${normalizePlaylistId(idOrUri)}"

    private fun rootlistPath(username: String): String = "playlist/v2/user/$username/rootlist"

    private fun normalizePlaylistId(idOrUri: String): String = idOrUri.substringAfterLast(':').trim()

    private fun playlistUri(idOrUri: String): String = "spotify:playlist:${normalizePlaylistId(idOrUri)}"

    internal fun normalizeEntryUri(idOrUri: String): String? {
        val trimmed = idOrUri.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("spotify:track:") -> trimmed
            trimmed.startsWith("spotify:local:") -> trimmed
            ':' !in trimmed -> "spotify:track:$trimmed"
            else -> null
        }
    }

    internal fun decodePlaylistRows(
        page: SpotifyProto,
        from: Int,
    ): List<PlaylistRow> {
        val contents = page.message(5) ?: return emptyList()
        val start = contents.number(1) ?: from
        return contents.messages(3).mapIndexedNotNull { index, item ->
            val uri = item.text(1)?.let(::normalizeEntryUri) ?: return@mapIndexedNotNull null
            PlaylistRow(start + index, uri, item.message(2)?.bytes(12))
        }
    }

    internal fun listChanges(
        revision: ByteArray?,
        ops: List<ByteArray>,
        username: String,
        now: Long = System.currentTimeMillis(),
    ): ByteArray =
        proto {
            if (revision != null) writeBytes(1, revision)
            writeBytes(
                2,
                proto {
                    if (revision != null) writeBytes(1, revision)
                    ops.forEach { writeBytes(2, it) }
                    writeBytes(
                        4,
                        proto {
                            writeString(1, username)
                            writeInt64(2, now)
                        },
                    )
                },
            )
        }

    internal fun addOp(
        uris: List<String>,
        first: Boolean = false,
        public: Boolean? = null,
        now: Long = System.currentTimeMillis(),
    ): ByteArray =
        proto {
            writeEnum(1, OP_ADD)
            writeBytes(
                2,
                proto {
                    uris.forEach { uri ->
                        writeBytes(
                            2,
                            proto {
                                writeString(1, uri)
                                writeBytes(
                                    2,
                                    proto {
                                        writeInt64(2, now)
                                        if (public != null) writeBool(10, public)
                                    },
                                )
                            },
                        )
                    }
                    if (first) writeBool(5, true) else writeBool(4, true)
                },
            )
        }

    internal fun removeOp(row: PlaylistRow): ByteArray =
        proto {
            writeEnum(1, OP_REM)
            writeBytes(
                3,
                proto {
                    writeInt32(1, row.index)
                    writeInt32(2, 1)
                    writeBytes(
                        3,
                        proto {
                            writeString(1, row.uri)
                            row.itemId?.let { id ->
                                writeBytes(2, proto { writeBytes(12, id) })
                            }
                        },
                    )
                    writeBool(7, true)
                },
            )
        }

    internal fun updateListAttributesOp(attributes: ByteArray): ByteArray =
        proto {
            writeEnum(1, OP_UPDATE_LIST_ATTRIBUTES)
            writeBytes(
                6,
                proto {
                    writeBytes(1, proto { writeBytes(1, attributes) })
                },
            )
        }

    internal fun createPlaylistRequest(
        name: String,
        description: String? = null,
    ): ByteArray =
        proto {
            writeBytes(
                1,
                updateListAttributesOp(
                    proto {
                        writeString(1, name)
                        if (!description.isNullOrBlank()) writeString(2, description)
                    },
                ),
            )
        }
}
