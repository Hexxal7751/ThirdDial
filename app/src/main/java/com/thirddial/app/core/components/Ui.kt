package com.thirddial.app.core.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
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
import com.thirddial.app.core.theme.LocalDialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun <T> load(initial: T, vararg keys: Any?, block: (Context) -> T): T {
    val context = LocalContext.current
    val state by produceState(initial, *keys, App.resumed) {
        value = withContext(Dispatchers.IO) { block(context) }
    }
    return state
}

@Composable
fun Page(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalDialColors.current
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.backgroundTop, c.backgroundBottom)))
            .safeDrawingPadding().padding(horizontal = 18.dp)
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
                Text(
                    title, Modifier.weight(1f).padding(start = 6.dp), fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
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
    val c = LocalDialColors.current
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.card)
            .border(1.dp, c.textPrimary.copy(alpha = 0.07f), shape)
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
    Icon(icon, label, Modifier.pressable(onClick).padding(10.dp).size(24.dp), tint = tint)
}

@Composable
fun RoundButton(
    label: String,
    color: Color,
    icon: ImageVector? = null,
    size: Dp = 66.dp,
    caption: Boolean = true,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.pressable(onClick).size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.18f), color))),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Icon(icon, label, Modifier.size(size * 0.42f), tint = Color.White)
            else Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        if (icon != null && caption) Text(label, Modifier.padding(top = 5.dp), fontSize = 12.sp)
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
                Modifier.clip(CircleShape)
                    .background(if (on) c.accent else c.textPrimary.copy(alpha = 0.07f))
                    .clickable { onSelect(option) }
                    .padding(horizontal = 15.dp, vertical = 9.dp),
                color = if (on) Color.White else c.textPrimary,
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
        shape = RoundedCornerShape(22.dp),
        keyboardOptions = KeyboardOptions(keyboardType = type),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
fun Avatar(name: String, photo: String?, size: Dp = 46.dp) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, photo) {
        value = withContext(Dispatchers.IO) {
            photo?.let { path ->
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(path))
                        ?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }
        }
    }
    val hue = (name.hashCode() and 0xFFFF) % 360f
    Box(
        Modifier.size(size).clip(CircleShape).background(
            Brush.linearGradient(
                listOf(Color.hsv(hue, 0.35f, 0.92f), Color.hsv((hue + 40f) % 360f, 0.55f, 0.70f))
            )
        ),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(
                name.firstOrNull { it.isLetter() }?.uppercase() ?: "#",
                color = Color.White, fontSize = (size.value * 0.4f).sp,
                lineHeight = (size.value * 0.5f).sp, fontWeight = FontWeight.SemiBold,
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
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, photo)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(name, color = nameColor, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val pause by lazy { glyph("M6,19h4V5H6v14zM14,5v14h4V5z") }
    val dialpad by lazy { glyph("M4,3h4v4H4zM10,3h4v4h-4zM16,3h4v4h-4zM4,9h4v4H4zM10,9h4v4h-4zM16,9h4v4h-4zM10,15h4v4h-4z") }
    val history by lazy { glyph("M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8z") }
    val merge by lazy { glyph("M17,20.41L18.41,19 15,15.59 13.59,17zM7.5,8H11v5.59L5.59,19 7,20.41l6,-6V8h3.5L12,3.5z") }
    val bluetooth by lazy { glyph("M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29zM13,5.83l1.88,1.88L13,9.59zM14.88,16.29L13,18.17v-3.76z") }
    val message by lazy { glyph("M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z") }
    val callEnd by lazy { glyph("M12,9c-1.6,0 -3.15,0.25 -4.6,0.72v3.1c0,0.39 -0.23,0.74 -0.56,0.9 -0.98,0.49 -1.87,1.12 -2.66,1.85 -0.18,0.18 -0.43,0.28 -0.7,0.28 -0.28,0 -0.53,-0.11 -0.71,-0.29L0.29,13.08c-0.18,-0.17 -0.29,-0.42 -0.29,-0.7s0.11,-0.53 0.29,-0.71C3.34,8.78 7.46,7 12,7s8.66,1.78 11.71,4.67c0.18,0.18 0.29,0.43 0.29,0.71s-0.11,0.53 -0.29,0.71l-2.48,2.48c-0.18,0.18 -0.43,0.29 -0.71,0.29 -0.27,0 -0.52,-0.11 -0.7,-0.28 -0.79,-0.74 -1.69,-1.36 -2.67,-1.85 -0.33,-0.16 -0.56,-0.5 -0.56,-0.9v-3.1C15.15,9.25 13.6,9 12,9z") }
}