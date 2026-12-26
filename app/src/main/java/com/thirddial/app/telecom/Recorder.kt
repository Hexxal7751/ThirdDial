package com.thirddial.app.telecom

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thirddial.app.App
import com.thirddial.app.data.query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Recording(val uri: Uri, val name: String, val date: Long, val duration: Long)

/** Records through the microphone and throws the file away if Android mutes it. */
object Recorder {
    var startedAt by mutableStateOf(0L)
        private set
    var problem by mutableStateOf("")
        private set

    private var recorder: MediaRecorder? = null
    private var output: Uri? = null
    private var file: ParcelFileDescriptor? = null
    private var silent = 0
    private val handler = Handler(Looper.getMainLooper())

    private val watch = object : Runnable {
        override fun run() {
            val active = recorder ?: return
            val muted = active.activeRecordingConfiguration?.isClientSilenced == true
            silent = if (active.maxAmplitude == 0) silent + 1 else 0
            if (muted || silent >= 4) {
                stop(App.app, keep = false)
                problem = "Android muted the mic for this call. Nothing was saved."
            } else {
                handler.postDelayed(this, 1500)
            }
        }
    }

    fun start(c: Context, label: String) {
        if (recorder != null) return
        problem = ""
        silent = 0
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            problem = "Allow the microphone first."
            return
        }
        val base = if (Build.VERSION.SDK_INT >= 31) Environment.DIRECTORY_RECORDINGS else Environment.DIRECTORY_MUSIC
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "${label.replace(Regex("[\\\\/:*?\"<>|]"), "_")} $stamp.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "$base/Third Dial")
        }
        runCatching {
            val target = c.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)!!
            output = target
            val descriptor = c.contentResolver.openFileDescriptor(target, "w")!!
            file = descriptor
            val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c)
            else @Suppress("DEPRECATION") MediaRecorder()
            recorder = media
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioSamplingRate(44100)
            media.setAudioEncodingBitRate(96000)
            media.setOutputFile(descriptor.fileDescriptor)
            media.prepare()
            media.start()
            startedAt = System.currentTimeMillis()
            handler.postDelayed(watch, 1500)
        }.onFailure {
            stop(c, keep = false)
            problem = "The recorder couldn't start."
        }
    }

    fun stop(c: Context, keep: Boolean = true) {
        handler.removeCallbacks(watch)
        val good = runCatching { recorder?.stop() }.isSuccess
        recorder?.release()
        recorder = null
        runCatching { file?.close() }
        file = null
        if (!keep || !good) output?.let { runCatching { c.contentResolver.delete(it, null, null) } }
        output = null
        startedAt = 0L
    }

    fun list(c: Context): List<Recording> {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DURATION,
        )
        return c.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
            "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?", arrayOf("%Third Dial%"),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        ) {
            Recording(
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.getLong(0)),
                it.getString(1) ?: "Recording", it.getLong(2) * 1000, it.getLong(3),
            )
        }
    }
}