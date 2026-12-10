package dev.jxl.smart_cockpit

import android.app.Activity
import android.os.SystemClock
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.protocol.types.PlayerState
import io.flutter.plugin.common.MethodChannel.Result

internal class SpotifyMedia(private val activity: Activity) {
    private val prefs = activity.getSharedPreferences("spotify_remote", Activity.MODE_PRIVATE)
    private var remote: SpotifyAppRemote? = null
    private var connecting = false
    private var authorizing = false
    private var coverUri: String? = null
    private var artwork: ByteArray? = null
    private var retryAt = 0L
    private var generation = 0
    private val available = mapOf("spotifyAvailable" to true)

    fun authorize(reply: Result) {
        if (remote?.isConnected == true) { reply.success(null); return }
        if (connecting) { reply.error("busy", "Spotify is connecting.", null); return }
        select(true)
        connect(true, reply)
    }

    private fun connect(prompt: Boolean, reply: Result?) {
        authorizing = prompt
        connecting = true
        val attempt = ++generation
        val params = ConnectionParams.Builder(BuildConfig.SPOTIFY_CLIENT_ID)
            .setRedirectUri("dev.jxl.smartcockpit://spotify-callback")
            .showAuthView(prompt).build()
        SpotifyAppRemote.connect(activity, params, object : Connector.ConnectionListener {
            override fun onConnected(service: SpotifyAppRemote) {
                if (attempt != generation || activity.isDestroyed) {
                    SpotifyAppRemote.disconnect(service)
                    reply?.error("cancelled", "Spotify connection closed.", null)
                    return
                }
                remote = service
                connecting = false
                prefs.edit().putBoolean("approved", true).apply()
                reply?.success(null)
            }
            override fun onFailure(error: Throwable) {
                if (attempt == generation) {
                    connecting = false
                    retryAt = SystemClock.elapsedRealtime() + 30000
                }
                reply?.error("spotify", "Could not connect. Check Spotify sign-in and app registration.", null)
            }
        })
    }

    fun state(reply: Result) {
        val service = remote
        if (service == null || !service.isConnected) {
            if (!connecting && prefs.getBoolean("approved", false) && prefs.getBoolean("selected", true) &&
                activity.hasWindowFocus() && SystemClock.elapsedRealtime() >= retryAt) connect(false, null)
            reply.success(available)
            return
        }
        service.playerApi.playerState.setResultCallback { state ->
            val track = state.track
            if (remote !== service || track == null) reply.success(available)
            else {
                val image = track.imageUri
                if (image?.raw != coverUri) {
                    coverUri = image?.raw
                    artwork = null
                    if (image != null) service.imagesApi.getImage(image, com.spotify.protocol.types.Image.Dimension.SMALL)
                        .setResultCallback { bitmap ->
                            if (remote === service && coverUri == image.raw && bitmap != null) {
                                artwork = java.io.ByteArrayOutputStream().use { bytes ->
                                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, bytes)
                                    bytes.toByteArray()
                                }
                            }
                        }.setErrorCallback { /* Artwork is optional. */ }
                }
                reply.success(available + mapOf(
                "artwork" to artwork,
                "title" to track.name, "artist" to track.artist?.name, "duration" to track.duration,
                "position" to state.playbackPosition, "playing" to !state.isPaused, "controllable" to true,
                "canToggle" to true, "canNext" to state.playbackRestrictions.canSkipNext,
                "canPrevious" to state.playbackRestrictions.canSkipPrev))
            }
        }.setErrorCallback { reply.success(available) }
    }

    fun control(command: String?, reply: Result) {
        val service = remote
        if (service == null || !service.isConnected) {
            reply.error("unavailable", "Spotify is disconnected.", null)
            return
        }
        val player = service.playerApi
        player.playerState.setResultCallback { state: PlayerState ->
            val call = when {
                remote !== service -> null
                command == "next" && state.playbackRestrictions.canSkipNext -> player.skipNext()
                command == "previous" && state.playbackRestrictions.canSkipPrev -> player.skipPrevious()
                command == "toggle" && state.isPaused -> player.resume()
                command == "toggle" -> player.pause()
                else -> null
            }
            if (call == null) reply.error("unsupported", "Spotify control unavailable.", null)
            else call.setResultCallback { reply.success(null) }
                .setErrorCallback { reply.error("spotify", "Spotify declined this control.", null) }
        }.setErrorCallback { reply.error("spotify", "Spotify state unavailable.", null) }
    }

    fun select(selected: Boolean) {
        prefs.edit().putBoolean("selected", selected).apply()
        if (!selected) close()
    }

    fun background() {
        if (!(connecting && authorizing)) close()
    }

    fun close() {
        coverUri = null
        artwork = null
        generation++
        connecting = false
        remote?.let { SpotifyAppRemote.disconnect(it) }
        remote = null
    }
}
