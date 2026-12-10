package dev.jxl.smart_cockpit

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel


class MainActivity : FlutterActivity() {
    private val local by lazy { CockpitPlayer(this) }
    private val spotify by lazy { SpotifyMedia(this) }

    private var reference: AudioTrack? = null

    private fun stopReference() {
        reference?.release()
        reference = null
    }

    private fun playReference(wave: ByteArray) {
        val size = 22050 * 2 * 4
        require(wave.size == 44 + size) { "Invalid reference clip." }
        stopReference()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(22050)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STATIC).build()
        reference = track
        try {
            check(track.write(wave, 44, size) == size) { "Incomplete reference clip." }
            track.play()
            android.os.Handler(mainLooper).postDelayed({
                if (reference === track) stopReference()
            }, 2400)
        } catch (error: Exception) {
            stopReference()
            throw error
        }
    }

    override fun configureFlutterEngine(engine: FlutterEngine) {
        super.configureFlutterEngine(engine)
        engine.platformViewsController.registry.registerViewFactory("cockpit/destination", DestinationMaps())
        MethodChannel(engine.dartExecutor.binaryMessenger, "dev.jxl.cockpit/platform")
            .setMethodCallHandler { call, result ->
                try {
                    when (call.method) {
                        "discoverCompanion" -> discoverCompanion(call.arguments as? String, result)
                        "loadDestinationShortcuts" -> result.success(getSharedPreferences("display", MODE_PRIVATE).getString("destinations", null))
                        "saveDestinationShortcuts" -> {
                            getSharedPreferences("display", MODE_PRIVATE).edit().putString("destinations", call.arguments as String).apply()
                            result.success(null)
                        }
                        "loadAppearance" -> result.success(getSharedPreferences("display", MODE_PRIVATE).getString("appearance", null))
                        "saveAppearance" -> {
                            getSharedPreferences("display", MODE_PRIVATE).edit().putString("appearance", call.arguments as String).apply()
                            result.success(null)
                        }
                        "loadLayout" -> result.success(getSharedPreferences("display", MODE_PRIVATE).getString("layout", null))
                        "saveLayout" -> {
                            getSharedPreferences("display", MODE_PRIVATE).edit().putString("layout", call.arguments as String).apply()
                            result.success(null)
                        }
                        "loadPairing" -> result.success(loadPairing())
                        "savePairing" -> {
                            savePairing(call.arguments as? String ?: error("Missing pairing."))
                            result.success(null)
                        }
                        "forgetPairing" -> {
                            check(getSharedPreferences("cockpit_secure", MODE_PRIVATE)
                                .edit().remove("pairing").commit()) { "Could not forget pairing." }
                            result.success(null)
                        }
                        "playSoundReference" -> {
                            playReference(call.arguments as ByteArray)
                            result.success(null)
                        }
                        "stopSoundReference" -> { stopReference(); result.success(null) }
                        "openBluetoothSettings" -> {
                            startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                            result.success(null)
                        }
                        "mediaAccess" -> spotify.authorize(result)
                        "pickMusic" -> local.pick(result)
                        "mediaState" -> local.state()?.let { result.success(it) } ?: spotify.state(result)
                        "mediaControl" -> if (local.state() != null) { local.toggle(call.arguments as? String); result.success(null) } else spotify.control(call.arguments as? String, result)
                        "openMusic" -> {
                            val target = when (call.arguments) {
                                "JioSaavn" -> "com.jio.media.jiobeats"
                                "Spotify" -> "com.spotify.music"
                                else -> error("Select JioSaavn or Spotify.")
                            }
                            val launch = packageManager.getLaunchIntentForPackage(target)
                                ?: error("Install ${call.arguments} on this phone first.")
                            local.closeTrack()
                            spotify.select(call.arguments == "Spotify")
                            startActivity(launch)
                            result.success(null)
                        }
                        "navigate" -> {
                            val destination = call.arguments as? String ?: ""
                            require(destination.isNotBlank() && destination.length <= 250) { "Enter a destination." }
                            val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + Uri.encode(destination))
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                            result.success(null)
                        }
                        else -> result.notImplemented()
                    }
                } catch (error: Exception) {
                    result.error("unavailable", error.message ?: "Action unavailable.", null)
                }
            }
    }

    private fun pairingKey(create: Boolean): SecretKey {
        val alias = "cockpit.client.pairing.v1"
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val previous = keys.getKey(alias, null) as? SecretKey
        if (previous != null) return previous
        check(create) { "Saved pairing key unavailable. Forget and pair again." }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    @Suppress("DEPRECATION")
    private fun discoverCompanion(name: String?, reply: MethodChannel.Result) {
        if (name == null || !name.matches(Regex("JXL-[0-9a-f]{16}"))) {
            reply.success(null)
            return
        }
        val nsd = getSystemService(android.net.nsd.NsdManager::class.java)
        val main = android.os.Handler(mainLooper)
        var done = false
        var resolving = false
        lateinit var search: android.net.nsd.NsdManager.DiscoveryListener
        fun finish(address: String?) {
            main.post {
                if (!done) {
                    done = true
                    try { nsd.stopServiceDiscovery(search) } catch (_: RuntimeException) {}
                    reply.success(address)
                }
            }
        }
        search = object : android.net.nsd.NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStopDiscoveryFailed(type: String, error: Int) {}
            override fun onStartDiscoveryFailed(type: String, error: Int) = finish(null)
            override fun onServiceLost(service: android.net.nsd.NsdServiceInfo) {}
            override fun onServiceFound(service: android.net.nsd.NsdServiceInfo) {
                if (service.serviceName != name) return
                main.post {
                    if (done || resolving) return@post
                    resolving = true
                    try {
                        nsd.resolveService(service, object : android.net.nsd.NsdManager.ResolveListener {
                            override fun onResolveFailed(info: android.net.nsd.NsdServiceInfo, error: Int) = finish(null)
                            override fun onServiceResolved(info: android.net.nsd.NsdServiceInfo) =
                                finish(if (info.port == 8443) info.attributes["ipv4"]?.toString(Charsets.US_ASCII) else null)
                        })
                    } catch (_: RuntimeException) { finish(null) }
                }
            }
        }
        nsd.discoverServices("_jxl-cockpit._tcp.", android.net.nsd.NsdManager.PROTOCOL_DNS_SD, search)
        main.postDelayed({ finish(null) }, 4500)
    }

    private fun loadPairing(): String? {
        val stored = getSharedPreferences("cockpit_secure", MODE_PRIVATE)
            .getString("pairing", null) ?: return null
        val fields = stored.split('.')
        check(fields.size == 2) { "Invalid saved pairing." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, pairingKey(false),
            GCMParameterSpec(128, Base64.decode(fields[0], Base64.NO_WRAP)))
        return cipher.doFinal(Base64.decode(fields[1], Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }

    private fun savePairing(data: String) {
        require(data.length in 1..512) { "Invalid pairing length." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, pairingKey(true))
        val stored = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." +
            Base64.encodeToString(cipher.doFinal(data.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        check(getSharedPreferences("cockpit_secure", MODE_PRIVATE)
            .edit().putString("pairing", stored).commit()) { "Could not save pairing." }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!local.picked(requestCode, resultCode, data)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onDestroy() {
        local.closeTrack()
        spotify.close()
        super.onDestroy()
    }

    override fun onStop() {
        stopReference()
        local.pause()
        spotify.background()
        super.onStop()
    }
}
