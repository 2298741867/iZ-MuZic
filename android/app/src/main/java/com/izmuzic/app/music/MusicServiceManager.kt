package com.izmuzic.app.music

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.izmuzic.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

private const val TAG = "MusicServiceManager"
private const val PREFS_NAME = "covenant_music_accounts"
private const val KEY_ACTIVE_PROVIDER = "active_provider"
private const val KEY_PENDING_STATE = "oauth_pending_state"
private const val KEY_PENDING_VERIFIER = "oauth_pending_verifier"
private const val KEY_PENDING_PROVIDER = "oauth_pending_provider"
private const val OAUTH_REDIRECT_URI = "covenantwarp://oauth"

enum class MusicProvider(
    val displayName: String,
    val shortName: String,
    val packageName: String,
    val loginWebUrl: String,
    val homeWebUrl: String,
    val searchWebPrefix: String
) {
    SPOTIFY(
        displayName = "Spotify",
        shortName = "Spotify",
        packageName = "com.spotify.music",
        loginWebUrl = "https://accounts.spotify.com/en/login",
        homeWebUrl = "https://open.spotify.com/",
        searchWebPrefix = "https://open.spotify.com/search/"
    ),
    YOUTUBE_MUSIC(
        displayName = "YouTube Music",
        shortName = "YT Music",
        packageName = "com.google.android.apps.youtube.music",
        loginWebUrl = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F",
        homeWebUrl = "https://music.youtube.com/",
        searchWebPrefix = "https://music.youtube.com/search?q="
    ),
    AMAZON_MUSIC(
        displayName = "Amazon Music",
        shortName = "Amazon",
        packageName = "com.amazon.mp3",
        loginWebUrl = "https://music.amazon.com/forceSignIn",
        homeWebUrl = "https://music.amazon.com/",
        searchWebPrefix = "https://music.amazon.com/search/"
    )
}

enum class MusicAuthMode {
    NONE,
    APP_WEB,
    OAUTH
}

data class MusicProviderConnection(
    val provider: MusicProvider,
    val isConnected: Boolean = false,
    val isAppInstalled: Boolean = false,
    val hasOAuthConfigured: Boolean = false,
    val authMode: MusicAuthMode = MusicAuthMode.NONE,
    val accountLabel: String? = null,
    val accessToken: String? = null
)

data class MusicAccountState(
    val activeProvider: MusicProvider = MusicProvider.SPOTIFY,
    val connections: Map<MusicProvider, MusicProviderConnection> = MusicProvider.entries.associateWith {
        MusicProviderConnection(provider = it)
    },
    val pendingWebLoginProvider: MusicProvider? = null,
    val isExchangingToken: Boolean = false
) {
    val activeConnection: MusicProviderConnection
        get() = connections[activeProvider] ?: MusicProviderConnection(provider = activeProvider)

    val connectedProviders: List<MusicProvider>
        get() = MusicProvider.entries.filter { connections[it]?.isConnected == true }
}

data class MusicLoginLaunch(
    val intent: Intent,
    val isOAuthPkce: Boolean
)

data class ResolvedTrackMetadata(
    val previewUrl: String? = null,
    val externalTrackUrl: String? = null,
    val artworkUrl: String? = null,
    val sourceLabel: String = "Preview"
)

data class ResolvedTrackPlayback(
    val song: DiscoveredSong,
    val provider: MusicProvider,
    val previewUrl: String?,
    val externalTrackUrl: String?,
    val artworkUrl: String?,
    val sourceLabel: String
)

/**
 * Manages Spotify, YouTube Music, and Amazon Music account sign-in (OAuth 2.0 PKCE when Client IDs
 * are configured via Secrets, or official app/browser sign-in), real playable track preview resolution
 * (Spotify / iTunes Search / Deezer), and external app playback intents.
 */
class MusicServiceManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<MusicAccountState> = _state.asStateFlow()

    fun refreshInstalledApps() {
        _state.update { current ->
            val updatedMap = current.connections.mapValues { (provider, conn) ->
                conn.copy(
                    isAppInstalled = isPackageInstalled(provider.packageName),
                    hasOAuthConfigured = getConfiguredClientId(provider) != null
                )
            }
            current.copy(connections = updatedMap)
        }
    }

    fun selectActiveProvider(provider: MusicProvider) {
        prefs.edit().putString(KEY_ACTIVE_PROVIDER, provider.name).apply()
        _state.update { it.copy(activeProvider = provider) }
    }

    fun prepareLogin(provider: MusicProvider): MusicLoginLaunch {
        val clientId = getConfiguredClientId(provider)
        if (clientId != null) {
            val verifier = generateCodeVerifier()
            val challenge = generateCodeChallenge(verifier)
            val oauthState = generateRandomToken(24)

            prefs.edit()
                .putString(KEY_PENDING_STATE, oauthState)
                .putString(KEY_PENDING_VERIFIER, verifier)
                .putString(KEY_PENDING_PROVIDER, provider.name)
                .apply()

            val authUri = when (provider) {
                MusicProvider.SPOTIFY -> Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
                    .appendQueryParameter("client_id", clientId)
                    .appendQueryParameter("response_type", "code")
                    .appendQueryParameter("redirect_uri", OAUTH_REDIRECT_URI)
                    .appendQueryParameter("code_challenge_method", "S256")
                    .appendQueryParameter("code_challenge", challenge)
                    .appendQueryParameter("scope", "user-read-private user-read-email")
                    .appendQueryParameter("state", oauthState)
                    .build()

                MusicProvider.YOUTUBE_MUSIC -> Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
                    .appendQueryParameter("client_id", clientId)
                    .appendQueryParameter("response_type", "code")
                    .appendQueryParameter("redirect_uri", OAUTH_REDIRECT_URI)
                    .appendQueryParameter("code_challenge_method", "S256")
                    .appendQueryParameter("code_challenge", challenge)
                    .appendQueryParameter("scope", "https://www.googleapis.com/auth/youtube.readonly profile")
                    .appendQueryParameter("state", oauthState)
                    .build()

                MusicProvider.AMAZON_MUSIC -> Uri.parse("https://www.amazon.com/ap/oa").buildUpon()
                    .appendQueryParameter("client_id", clientId)
                    .appendQueryParameter("response_type", "code")
                    .appendQueryParameter("redirect_uri", OAUTH_REDIRECT_URI)
                    .appendQueryParameter("code_challenge_method", "S256")
                    .appendQueryParameter("code_challenge", challenge)
                    .appendQueryParameter("scope", "profile")
                    .appendQueryParameter("state", oauthState)
                    .build()
            }

            return MusicLoginLaunch(
                intent = Intent(Intent.ACTION_VIEW, authUri),
                isOAuthPkce = true
            )
        }

        // Launch official app if installed, otherwise official provider sign-in web portal
        _state.update { it.copy(pendingWebLoginProvider = provider) }
        val appLaunchIntent = if (isPackageInstalled(provider.packageName)) {
            context.packageManager.getLaunchIntentForPackage(provider.packageName)
        } else {
            null
        }
        val intent = appLaunchIntent ?: Intent(Intent.ACTION_VIEW, Uri.parse(provider.loginWebUrl))
        return MusicLoginLaunch(intent = intent, isOAuthPkce = false)
    }

    fun confirmWebSessionConnected(provider: MusicProvider) {
        val label = if (isPackageInstalled(provider.packageName)) {
            "Signed in via ${provider.displayName} App"
        } else {
            "Signed in via ${provider.displayName} Web"
        }
        saveConnection(
            provider = provider,
            authMode = MusicAuthMode.APP_WEB,
            accountLabel = label,
            accessToken = null
        )
        _state.update { it.copy(pendingWebLoginProvider = null) }
    }

    fun dismissPendingWebLogin() {
        _state.update { it.copy(pendingWebLoginProvider = null) }
    }

    fun disconnectProvider(provider: MusicProvider) {
        prefs.edit()
            .remove("conn_${provider.name}_connected")
            .remove("conn_${provider.name}_mode")
            .remove("conn_${provider.name}_label")
            .remove("conn_${provider.name}_token")
            .apply()

        _state.update { current ->
            val updated = current.connections.toMutableMap()
            updated[provider] = MusicProviderConnection(
                provider = provider,
                isConnected = false,
                isAppInstalled = isPackageInstalled(provider.packageName),
                hasOAuthConfigured = getConfiguredClientId(provider) != null
            )
            current.copy(connections = updated)
        }
    }

    suspend fun handleOAuthRedirect(uri: Uri): MusicProvider? {
        if (uri.scheme != "covenantwarp" || uri.host != "oauth") return null
        val code = uri.getQueryParameter("code") ?: return null
        val returnedState = uri.getQueryParameter("state")
        val expectedState = prefs.getString(KEY_PENDING_STATE, null)
        val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
        val providerName = prefs.getString(KEY_PENDING_PROVIDER, null)

        if (expectedState != null && returnedState != expectedState) {
            Log.w(TAG, "OAuth state mismatch; ignoring callback")
            return null
        }

        val provider = runCatching {
            MusicProvider.valueOf(providerName ?: "")
        }.getOrNull() ?: return null
        val clientId = getConfiguredClientId(provider) ?: return null
        if (verifier.isNullOrBlank()) return null

        _state.update { it.copy(isExchangingToken = true) }
        return try {
            val token = exchangeAuthorizationCode(
                provider = provider,
                clientId = clientId,
                code = code,
                codeVerifier = verifier
            )
            val profileLabel = if (token != null) {
                fetchProfileDisplayName(provider, token) ?: "${provider.displayName} OAuth Connected"
            } else {
                null
            }
            if (token != null) {
                saveConnection(
                    provider = provider,
                    authMode = MusicAuthMode.OAUTH,
                    accountLabel = profileLabel,
                    accessToken = token
                )
                provider
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "OAuth code exchange failed for ${provider.displayName}", e)
            null
        } finally {
            prefs.edit()
                .remove(KEY_PENDING_STATE)
                .remove(KEY_PENDING_VERIFIER)
                .remove(KEY_PENDING_PROVIDER)
                .apply()
            _state.update { it.copy(isExchangingToken = false) }
        }
    }

    /**
     * Resolves an immediately audible stream preview URL (from Spotify Web API if OAuth token is
     * present, otherwise official iTunes Search API / Deezer API) plus a provider track link.
     */
    suspend fun resolvePlayableTrack(
        song: DiscoveredSong,
        provider: MusicProvider
    ): ResolvedTrackPlayback = withContext(Dispatchers.IO) {
        val searchTerm = song.searchQuery.ifBlank { "${song.title} ${song.artist}" }.trim()
        val connection = _state.value.connections[provider]

        var spotifyMeta: ResolvedTrackMetadata? = null
        if (provider == MusicProvider.SPOTIFY && !connection?.accessToken.isNullOrBlank()) {
            spotifyMeta = fetchSpotifyTrackMetadata(searchTerm, connection!!.accessToken!!)
            if (!spotifyMeta?.previewUrl.isNullOrBlank()) {
                return@withContext ResolvedTrackPlayback(
                    song = song,
                    provider = provider,
                    previewUrl = spotifyMeta!!.previewUrl,
                    externalTrackUrl = spotifyMeta.externalTrackUrl,
                    artworkUrl = spotifyMeta.artworkUrl,
                    sourceLabel = "Spotify Stream Preview"
                )
            }
        }

        val itunesMeta = fetchItunesTrackMetadata(searchTerm)
        if (!itunesMeta?.previewUrl.isNullOrBlank()) {
            return@withContext ResolvedTrackPlayback(
                song = song,
                provider = provider,
                previewUrl = itunesMeta!!.previewUrl,
                externalTrackUrl = spotifyMeta?.externalTrackUrl ?: buildExternalSearchUrl(searchTerm, provider),
                artworkUrl = spotifyMeta?.artworkUrl ?: itunesMeta.artworkUrl,
                sourceLabel = "${provider.shortName} · In-App Audio Preview"
            )
        }

        val deezerMeta = fetchDeezerTrackMetadata(searchTerm)
        if (!deezerMeta?.previewUrl.isNullOrBlank()) {
            return@withContext ResolvedTrackPlayback(
                song = song,
                provider = provider,
                previewUrl = deezerMeta!!.previewUrl,
                externalTrackUrl = spotifyMeta?.externalTrackUrl ?: buildExternalSearchUrl(searchTerm, provider),
                artworkUrl = spotifyMeta?.artworkUrl ?: deezerMeta.artworkUrl,
                sourceLabel = "${provider.shortName} · In-App Audio Preview"
            )
        }

        ResolvedTrackPlayback(
            song = song,
            provider = provider,
            previewUrl = null,
            externalTrackUrl = spotifyMeta?.externalTrackUrl ?: buildExternalSearchUrl(searchTerm, provider),
            artworkUrl = spotifyMeta?.artworkUrl,
            sourceLabel = provider.displayName
        )
    }

    suspend fun resolvePlaySongIntent(query: String, provider: MusicProvider): Intent {
        return resolvePlaySongIntent(query = query, provider = provider, exactExternalUrl = null)
    }

    suspend fun resolvePlaySongIntent(
        query: String,
        provider: MusicProvider,
        exactExternalUrl: String?
    ): Intent {
        val cleanQuery = query.trim().ifBlank { "ambient electronic" }
        val connection = _state.value.connections[provider]

        if (!exactExternalUrl.isNullOrBlank()) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(exactExternalUrl))
            if (isPackageInstalled(provider.packageName) &&
                (exactExternalUrl.startsWith("spotify:") || exactExternalUrl.contains("spotify.com"))
            ) {
                intent.setPackage(provider.packageName)
            }
            return intent
        }

        // If Spotify OAuth token is active, resolve exact track URL/URI via Spotify Search API
        if (provider == MusicProvider.SPOTIFY && !connection?.accessToken.isNullOrBlank()) {
            val exactMeta = fetchSpotifyTrackMetadata(cleanQuery, connection!!.accessToken!!)
            val exactUri = exactMeta?.externalTrackUrl
            if (exactUri != null) {
                return Intent(Intent.ACTION_VIEW, Uri.parse(exactUri))
            }
        }

        // If native music app is installed, launch direct media-play-from-search into that app
        if (isPackageInstalled(provider.packageName)) {
            val mediaPlayIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(provider.packageName)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, cleanQuery)
            }
            if (mediaPlayIntent.resolveActivity(context.packageManager) != null) {
                return mediaPlayIntent
            }
        }

        val encoded = Uri.encode(cleanQuery)
        val uri = when (provider) {
            MusicProvider.SPOTIFY -> {
                if (isPackageInstalled(provider.packageName)) {
                    Uri.parse("spotify:search:$encoded")
                } else {
                    Uri.parse("${provider.searchWebPrefix}$encoded")
                }
            }
            MusicProvider.YOUTUBE_MUSIC -> Uri.parse("${provider.searchWebPrefix}$encoded")
            MusicProvider.AMAZON_MUSIC -> Uri.parse("${provider.searchWebPrefix}$encoded")
        }
        return Intent(Intent.ACTION_VIEW, uri)
    }

    private fun buildExternalSearchUrl(query: String, provider: MusicProvider): String {
        val encoded = Uri.encode(query)
        return when (provider) {
            MusicProvider.SPOTIFY -> if (isPackageInstalled(provider.packageName)) {
                "spotify:search:$encoded"
            } else {
                "${provider.searchWebPrefix}$encoded"
            }
            MusicProvider.YOUTUBE_MUSIC -> "${provider.searchWebPrefix}$encoded"
            MusicProvider.AMAZON_MUSIC -> "${provider.searchWebPrefix}$encoded"
        }
    }

    private fun saveConnection(
        provider: MusicProvider,
        authMode: MusicAuthMode,
        accountLabel: String?,
        accessToken: String?
    ) {
        prefs.edit()
            .putBoolean("conn_${provider.name}_connected", true)
            .putString("conn_${provider.name}_mode", authMode.name)
            .putString("conn_${provider.name}_label", accountLabel)
            .putString("conn_${provider.name}_token", accessToken)
            .putString(KEY_ACTIVE_PROVIDER, provider.name)
            .apply()

        _state.update { current ->
            val updated = current.connections.toMutableMap()
            updated[provider] = MusicProviderConnection(
                provider = provider,
                isConnected = true,
                isAppInstalled = isPackageInstalled(provider.packageName),
                hasOAuthConfigured = getConfiguredClientId(provider) != null,
                authMode = authMode,
                accountLabel = accountLabel,
                accessToken = accessToken
            )
            current.copy(activeProvider = provider, connections = updated)
        }
    }

    private fun loadInitialState(): MusicAccountState {
        val activeName = prefs.getString(KEY_ACTIVE_PROVIDER, MusicProvider.SPOTIFY.name)
        val active = runCatching { MusicProvider.valueOf(activeName ?: "SPOTIFY") }
            .getOrDefault(MusicProvider.SPOTIFY)

        val map = MusicProvider.entries.associateWith { provider ->
            val connected = prefs.getBoolean("conn_${provider.name}_connected", false)
            val modeName = prefs.getString("conn_${provider.name}_mode", MusicAuthMode.NONE.name)
            val mode = runCatching { MusicAuthMode.valueOf(modeName ?: "NONE") }
                .getOrDefault(MusicAuthMode.NONE)
            val label = prefs.getString("conn_${provider.name}_label", null)
            val token = prefs.getString("conn_${provider.name}_token", null)
            MusicProviderConnection(
                provider = provider,
                isConnected = connected,
                isAppInstalled = isPackageInstalled(provider.packageName),
                hasOAuthConfigured = getConfiguredClientId(provider) != null,
                authMode = mode,
                accountLabel = label,
                accessToken = token
            )
        }
        return MusicAccountState(activeProvider = active, connections = map)
    }

    private fun getConfiguredClientId(provider: MusicProvider): String? {
        val raw = when (provider) {
            MusicProvider.SPOTIFY -> BuildConfig.SPOTIFY_CLIENT_ID
            MusicProvider.YOUTUBE_MUSIC -> BuildConfig.YOUTUBE_CLIENT_ID
            MusicProvider.AMAZON_MUSIC -> BuildConfig.AMAZON_CLIENT_ID
        }.trim()
        if (raw.isEmpty() || raw.startsWith("MY_")) return null
        return raw
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun exchangeAuthorizationCode(
        provider: MusicProvider,
        clientId: String,
        code: String,
        codeVerifier: String
    ): String? = withContext(Dispatchers.IO) {
        val tokenEndpoint = when (provider) {
            MusicProvider.SPOTIFY -> "https://accounts.spotify.com/api/token"
            MusicProvider.YOUTUBE_MUSIC -> "https://oauth2.googleapis.com/token"
            MusicProvider.AMAZON_MUSIC -> "https://api.amazon.com/auth/o2/token"
        }
        val body = listOf(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to OAUTH_REDIRECT_URI,
            "client_id" to clientId,
            "code_verifier" to codeVerifier
        ).joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        val conn = (URL(tokenEndpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return@withContext null
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            json.optString("access_token").takeIf { it.isNotBlank() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchProfileDisplayName(provider: MusicProvider, token: String): String? =
        withContext(Dispatchers.IO) {
            val endpoint = when (provider) {
                MusicProvider.SPOTIFY -> "https://api.spotify.com/v1/me"
                MusicProvider.YOUTUBE_MUSIC -> "https://www.googleapis.com/oauth2/v2/userinfo"
                MusicProvider.AMAZON_MUSIC -> "https://api.amazon.com/user/profile"
            }
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val name = json.optString("display_name")
                    .ifBlank { json.optString("name") }
                    .ifBlank { json.optString("email") }
                name.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun fetchSpotifyTrackMetadata(query: String, token: String): ResolvedTrackMetadata? =
        withContext(Dispatchers.IO) {
            val url = "https://api.spotify.com/v1/search?q=${URLEncoder.encode(query, "UTF-8")}&type=track&limit=3"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val raw = conn.inputStream.bufferedReader().readText()
                parseSpotifyTrackJson(raw, isPackageInstalled(MusicProvider.SPOTIFY.packageName))
            } catch (e: Exception) {
                Log.w(TAG, "Spotify track lookup failed", e)
                null
            } finally {
                conn.disconnect()
            }
        }

    internal fun parseSpotifyTrackJson(
        rawJson: String,
        spotifyInstalled: Boolean
    ): ResolvedTrackMetadata? {
        val root = JSONObject(rawJson)
        val items = root.optJSONObject("tracks")?.optJSONArray("items") ?: return null
        if (items.length() == 0) return null

        var bestExternal: String? = null
        var bestArt: String? = null
        var bestPreview: String? = null

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val uri = item.optString("uri").takeIf { it.isNotBlank() }
            val external = item.optJSONObject("external_urls")?.optString("spotify")?.takeIf { it.isNotBlank() }
            val trackUrl = if (spotifyInstalled && uri != null) uri else external ?: uri
            val preview = item.optString("preview_url").takeIf { it.isNotBlank() && it != "null" }
            val art = item.optJSONObject("album")?.optJSONArray("images")?.optJSONObject(0)?.optString("url")

            if (bestExternal == null) {
                bestExternal = trackUrl
                bestArt = art
            }
            if (preview != null) {
                bestPreview = preview
                bestExternal = trackUrl ?: bestExternal
                bestArt = art ?: bestArt
                break
            }
        }
        return ResolvedTrackMetadata(
            previewUrl = bestPreview,
            externalTrackUrl = bestExternal,
            artworkUrl = bestArt,
            sourceLabel = "Spotify"
        )
    }

    private suspend fun fetchItunesTrackMetadata(query: String): ResolvedTrackMetadata? =
        withContext(Dispatchers.IO) {
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&media=music&entity=song&limit=3"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val raw = conn.inputStream.bufferedReader().readText()
                parseItunesPreviewJson(raw)
            } catch (e: Exception) {
                Log.w(TAG, "iTunes preview lookup failed", e)
                null
            } finally {
                conn.disconnect()
            }
        }

    internal fun parseItunesPreviewJson(rawJson: String): ResolvedTrackMetadata? {
        val root = JSONObject(rawJson)
        val results = root.optJSONArray("results") ?: return null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val preview = item.optString("previewUrl").takeIf { it.isNotBlank() && it != "null" }
                ?: continue
            val external = item.optString("trackViewUrl").takeIf { it.isNotBlank() }
            val art = item.optString("artworkUrl100").takeIf { it.isNotBlank() }
            return ResolvedTrackMetadata(
                previewUrl = preview,
                externalTrackUrl = external,
                artworkUrl = art,
                sourceLabel = "iTunes Audio Preview"
            )
        }
        return null
    }

    private suspend fun fetchDeezerTrackMetadata(query: String): ResolvedTrackMetadata? =
        withContext(Dispatchers.IO) {
            val url = "https://api.deezer.com/search?q=${URLEncoder.encode(query, "UTF-8")}&limit=3"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val raw = conn.inputStream.bufferedReader().readText()
                parseDeezerPreviewJson(raw)
            } catch (e: Exception) {
                Log.w(TAG, "Deezer preview lookup failed", e)
                null
            } finally {
                conn.disconnect()
            }
        }

    internal fun parseDeezerPreviewJson(rawJson: String): ResolvedTrackMetadata? {
        val root = JSONObject(rawJson)
        val data = root.optJSONArray("data") ?: return null
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val preview = item.optString("preview").takeIf { it.isNotBlank() && it != "null" }
                ?: continue
            val link = item.optString("link").takeIf { it.isNotBlank() }
            val art = item.optJSONObject("album")?.optString("cover_medium")?.takeIf { it.isNotBlank() }
            return ResolvedTrackMetadata(
                previewUrl = preview,
                externalTrackUrl = link,
                artworkUrl = art,
                sourceLabel = "Deezer Audio Preview"
            )
        }
        return null
    }

    private fun generateCodeVerifier(): String = generateRandomToken(64)

    private fun generateRandomToken(length: Int): String {
        val bytes = ByteArray(length)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            .take(length)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
