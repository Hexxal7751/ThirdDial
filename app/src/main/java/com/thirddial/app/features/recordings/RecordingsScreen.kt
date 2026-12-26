package com.thirddial.app.features.recordings

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.CallGreen
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.telecom.Recorder
import com.thirddial.app.telecom.Recording
import com.thirddial.app.toast

@Composable
fun RecordingsScreen() {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var rev by remember { mutableIntStateOf(0) }
    val list = load(emptyList<Recording>(), rev) { Recorder.list(it) }
    var playing by remember { mutableStateOf<Uri?>(null) }
    var doomed by remember { mutableStateOf<Recording?>(null) }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    fun toggle(item: Recording) {
        player.reset()
        if (playing == item.uri) {
            playing = null
            return
        }
        runCatching {
            player.setDataSource(context, item.uri)
            player.setOnCompletionListener { playing = null }
            player.prepare()
            player.start()
            playing = item.uri
        }.onFailure { context.toast("Can't play this file") }
    }

    Page("Recordings") {
        if (list.isEmpty()) Empty("No recordings yet. The tape is patiently waiting.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list) { item ->
                Glass {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(
                            "Play", CallGreen, if (playing == item.uri) Art.stop else Icons.Filled.PlayArrow,
                            44.dp, caption = false,
                        ) { toggle(item) }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(item.name, maxLines = 2, fontSize = 14.sp)
                            Text(
                                "${DateUtils.getRelativeTimeSpanString(item.date)} • ${DateUtils.formatElapsedTime(item.duration / 1000)}",
                                color = colors.textSecondary, fontSize = 12.sp,
                            )
                        }
                        IconBtn(Icons.Filled.Share, "Share") {
                            val send = Intent(Intent.ACTION_SEND).setType("audio/mp4")
                                .putExtra(Intent.EXTRA_STREAM, item.uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "Share recording"))
                        }
                        IconBtn(Icons.Filled.Delete, "Delete") { doomed = item }
                    }
                }
            }
        }
    }
    doomed?.let { item ->
        Confirm("Delete recording?", item.name, { doomed = null }) {
            player.reset()
            playing = null
            runCatching { context.contentResolver.delete(item.uri, null, null) }
            rev++
        }
    }
}