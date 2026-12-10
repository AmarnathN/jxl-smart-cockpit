package dev.jxl.smart_cockpit

import android.app.Activity
import android.content.Intent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import io.flutter.plugin.common.MethodChannel.Result

@Suppress("DEPRECATION")
internal class CockpitPlayer(private val activity: Activity) {
    private var player: MediaPlayer? = null
    private var pending: Result? = null
    private var ready = false
    private var title = ""
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focus = AudioManager.OnAudioFocusChangeListener { if (it < 0) pause() }

    fun pick(result: Result) {
        check(pending == null) { "Music picker is already open." }
        activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }, 9274)
        pending = result
    }

    fun picked(code: Int, response: Int, data: Intent?): Boolean {
        if (code != 9274) return false
        val reply = pending ?: return true
        pending = null
        val uri = data?.data
        if (response != Activity.RESULT_OK || uri == null) { reply.success(null); return true }
        closeTrack()
        try {
            require(uri.scheme == "content")
            title = activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: "Audio file"
            val media = MediaPlayer()
            player = media
            media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            media.setDataSource(activity, uri)
            media.setOnPreparedListener { if (player === it) ready = true }
            media.setOnCompletionListener { audio.abandonAudioFocus(focus) }
            media.setOnErrorListener { _, _, _ ->
                closeTrack()
                android.widget.Toast.makeText(activity, "This audio file could not be played.", android.widget.Toast.LENGTH_SHORT).show()
                true
            }
            media.prepareAsync()
            reply.success(null)
        } catch (_: Exception) {
            closeTrack()
            reply.error("audio", "Could not open this audio file.", null)
        }
        return true
    }

    fun state(): Map<String, Any>? {
        val media = player ?: return null
        return mapOf("title" to title, "source" to "On this device", "controllable" to ready,
            "canToggle" to ready, "playing" to (ready && media.isPlaying),
            "position" to (if (ready) media.currentPosition else 0), "duration" to (if (ready) media.duration else 0))
    }

    fun toggle(command: String?) {
        check(ready && command == "toggle")
        val media = checkNotNull(player)
        if (media.isPlaying) pause()
        else {
            check(audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                    == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Audio focus unavailable." }
            media.start()
        }
    }

    fun pause() {
        if (ready && player?.isPlaying == true) player?.pause()
        audio.abandonAudioFocus(focus)
    }

    fun closeTrack() {
        ready = false
        player?.release()
        player = null
        audio.abandonAudioFocus(focus)
    }
}
