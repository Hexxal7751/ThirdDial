package com.thirddial.app.core.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.App
import com.thirddial.app.Nav
import com.thirddial.app.core.theme.Headline
import com.thirddial.app.core.theme.LocalDialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val NavSpace = 84.dp

private val loaded = HashMap<Any, Any?>()

/** Loads off the main thread and shows the last result immediately on revisit. */
@Composable
fun <T> load(initial: T, vararg keys: Any?, block: (Context) -> T): T {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val slot: Any = listOf(currentCompositeKeyHash, initial?.javaClass, keys.toList())
    @Suppress("UNCHECKED_CAST")
    val start = if (loaded.containsKey(slot)) loaded[slot] as T else initial
    val state by produceState(start, *keys, App.resumed) {
        value = withContext(Dispatchers.IO) { block(context) }
        loaded[slot] = value
    }
    return state
}

fun cardShape(first: Boolean, last: Boolean) = RoundedCornerShape(
    topStart = if (first) 24.dp else 0.dp, topEnd = if (first) 24.dp else 0.dp,
    bottomStart = if (last) 24.dp else 0.dp, bottomEnd = if (last) 24.dp else 0.dp,
)

@Composable
fun Page(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalDialColors.current
    val back = onBack ?: if (title != null && Nav.stack.size > 1) ({ Nav.back() }) else null
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.backgroundTop, c.backgroundBottom, c.backgroundBottom)))
            .safeDrawingPadding().padding(horizontal = 12.dp)
    ) {
        if (title != null) {
            Text(
                title, Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp),
                textAlign = TextAlign.Center, fontFamily = Headline, fontWeight = FontWeight.SemiBold,
                fontSize = 30.sp, lineHeight = 38.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (back != null) IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = back)
                Spacer(Modifier.weight(1f))
                actions()
            }
        }
        content()
    }
}

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(LocalDialColors.current.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    tint: Color = LocalDialColors.current.textPrimary,
    onClick: () -> Unit,
) {
    Icon(icon, label, Modifier.pressable(onClick).padding(11.dp).size(24.dp), tint = tint)
}

@Composable
fun RoundButton(
    label: String,
    color: Color,
    icon: ImageVector? = null,
    size: Dp = 64.dp,
    caption: Boolean = true,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.pressable(onClick).size(size).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Icon(icon, label, Modifier.size(size * 0.44f), tint = tint)
            else Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        if (icon != null && caption) Text(label, Modifier.padding(top = 6.dp), fontSize = 13.sp)
    }
}

@Composable
fun Chips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalDialColors.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            Text(
                option,
                Modifier.pressable({ onSelect(option) })
                    .background(if (on) c.textPrimary else c.textPrimary.copy(alpha = 0.09f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                color = if (on) c.backgroundBottom else c.textPrimary,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
fun Input(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    type: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        placeholder = { Text(label) },
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(keyboardType = type),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

private val pastels = listOf(
    Color(0xFF9E8CF5), Color(0xFF7FA8F8), Color(0xFFF48FB1), Color(0xFFFFAB76),
    Color(0xFF6FCBEA), Color(0xFFC9C25E), Color(0xFF6FD3A6), Color(0xFFE59A8F),
)

fun pastel(name: String): Color = pastels[(name.hashCode() and 0x7FFFFFFF) % pastels.size]

private val photos = object : LruCache<String, ImageBitmap>(16 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height / 256
}

@Composable
fun Avatar(name: String, photo: String?, size: Dp = 40.dp) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(photo?.let { photos.get(it) }, photo) {
        value = photo?.let { photos.get(it) }
        if (photo != null && value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(photo))
                        ?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }?.also { photos.put(photo, it) }
        }
    }
    val initials = name.split(' ').filter { it.firstOrNull()?.isLetterOrDigit() == true }
        .take(2).joinToString("") { it.first().uppercase() }
    Box(Modifier.size(size).clip(CircleShape).background(pastel(name)), contentAlignment = Alignment.Center) {
        val bitmap = image
        when {
            bitmap != null -> Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            initials.isEmpty() || name.count { it.isDigit() } > 4 ->
                Icon(Glyphs.person, null, Modifier.size(size * 0.55f), tint = Color.White)
            else -> Text(
                initials, color = Color.White, fontSize = (size.value * 0.36f).sp,
                lineHeight = (size.value * 0.45f).sp,
            )
        }
    }
}

@Composable
fun PersonRow(
    name: String,
    sub: String,
    photo: String?,
    nameColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).then(modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, photo)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(name, color = nameColor, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(
                sub, color = LocalDialColors.current.textSecondary, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
fun Empty(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = LocalDialColors.current.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun Confirm(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text("Yes") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

object Glyphs {
    private fun glyph(path: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val mic by lazy { glyph("M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17,11c0,2.76 -2.24,5 -5,5s-5,-2.24 -5,-5H5c0,3.53 2.61,6.43 6,6.92V21h2v-3.08c3.39,-0.49 6,-3.39 6,-6.92z") }
    val micOff by lazy { glyph("M19,11h-1.7c0,0.74 -0.16,1.43 -0.43,2.05l1.23,1.23c0.56,-0.98 0.9,-2.09 0.9,-3.28zM14.98,11.17c0,-0.06 0.02,-0.11 0.02,-0.17V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v0.18zM4.27,3L3,4.27l6.01,6.01V11c0,1.66 1.33,3 2.99,3 0.22,0 0.44,-0.03 0.65,-0.08l1.66,1.66c-0.71,0.33 -1.5,0.52 -2.31,0.52 -2.76,0 -5.3,-2.1 -5.3,-5.1H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c0.91,-0.13 1.77,-0.45 2.54,-0.9L19.73,21 21,19.73z") }
    val speaker by lazy { glyph("M3,9v6h4l5,5V4L7,9H3zM16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02zM14,3.23v2.06c2.89,0.86 5,3.54 5,6.71s-2.11,5.85 -5,6.71v2.06c4.01,-0.91 7,-4.49 7,-8.77s-2.99,-7.86 -7,-8.77z") }
    val dialpad by lazy { glyph("M12,19c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM6,1c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM6,7c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM6,13c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM18,5c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM12,13c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM18,13c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM18,7c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM12,7c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM12,1c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z") }
    val history by lazy { glyph("M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8z") }
    val bluetooth by lazy { glyph("M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29zM13,5.83l1.88,1.88L13,9.59zM14.88,16.29L13,18.17v-3.76z") }
    val callEnd by lazy { glyph("M12,9c-1.6,0 -3.15,0.25 -4.6,0.72v3.1c0,0.39 -0.23,0.74 -0.56,0.9 -0.98,0.49 -1.87,1.12 -2.66,1.85 -0.18,0.18 -0.43,0.28 -0.7,0.28 -0.28,0 -0.53,-0.11 -0.71,-0.29L0.29,13.08c-0.18,-0.17 -0.29,-0.42 -0.29,-0.7s0.11,-0.53 0.29,-0.71C3.34,8.78 7.46,7 12,7s8.66,1.78 11.71,4.67c0.18,0.18 0.29,0.43 0.29,0.71s-0.11,0.53 -0.29,0.71l-2.48,2.48c-0.18,0.18 -0.43,0.29 -0.71,0.29 -0.27,0 -0.52,-0.11 -0.7,-0.28 -0.79,-0.74 -1.69,-1.36 -2.67,-1.85 -0.33,-0.16 -0.56,-0.5 -0.56,-0.9v-3.1C15.15,9.25 13.6,9 12,9z") }
    val person by lazy { glyph("M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z") }
    val addPerson by lazy { glyph("M15,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM6,10V7H4v3H1v2h3v3h2v-3h3v-2zM15,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z") }
    val chat by lazy { glyph("M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z") }
    val pauseCircle by lazy { glyph("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM11,16H9V8h2zM15,16h-2V8h2z") }
    val bolt by lazy { glyph("M11,21h-1l1,-7H7.5c-0.58,0 -0.57,-0.32 -0.38,-0.66C8.48,10.94 10.42,7.54 13,3h1l-1,7h3.5c0.49,0 0.56,0.33 0.47,0.51C12.96,17.55 11,21 11,21z") }
    val voicemail by lazy { glyph("M18.5,6C15.46,6 13,8.46 13,11.5c0,1.33 0.47,2.55 1.26,3.5H9.74c0.79,-0.95 1.26,-2.17 1.26,-3.5C11,8.46 8.54,6 5.5,6S0,8.46 0,11.5 2.46,17 5.5,17h13c3.04,0 5.5,-2.46 5.5,-5.5S21.54,6 18.5,6zM5.5,15C3.57,15 2,13.43 2,11.5S3.57,8 5.5,8 9,9.57 9,11.5 7.43,15 5.5,15zM18.5,15c-1.93,0 -3.5,-1.57 -3.5,-3.5S16.57,8 18.5,8 22,9.57 22,11.5 20.43,15 18.5,15z") }
    val callReceived by lazy { glyph("M20,5.41L18.59,4 7,15.59V9H5v10h10v-2H8.41z") }
    val callMade by lazy { glyph("M9,5v2h6.59L4,18.59 5.41,20 17,8.41V15h2V5z") }
    val callMissed by lazy { glyph("M19.59,7L12,14.59 6.41,9H11V7H3v8h2v-4.59l7,7 9,-9z") }
    val block by lazy { glyph("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z") }
    val filter by lazy { glyph("M10,18h4v-2h-4zM3,6v2h18V6zM6,13h12v-2H6z") }
    val work by lazy { glyph("M20,6h-4V4c0,-1.11 -0.89,-2 -2,-2h-4c-1.11,0 -2,0.89 -2,2v2H4c-1.11,0 -1.99,0.89 -1.99,2L2,19c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8c0,-1.11 -0.89,-2 -2,-2zM14,6h-4V4h4z") }
}