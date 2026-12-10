package dev.jxl.smart_cockpit

import android.app.Activity
import io.flutter.plugin.common.MethodChannel.Result

internal class SpotifyMedia(activity: Activity) {
    fun state(reply: Result) = reply.success(emptyMap<String, Any>())
    fun authorize(reply: Result) = reply.error("unavailable", "Spotify remote access is not configured.", null)
    fun control(command: String?, reply: Result) = authorize(reply)
    fun select(selected: Boolean) {}
    fun background() {}
    fun close() {}
}
