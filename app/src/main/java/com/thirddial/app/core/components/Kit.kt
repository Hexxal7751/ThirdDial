package com.thirddial.app.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.theme.CallGreen
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.Prefs

object Art {
    private fun draw(path: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val ghost by lazy { draw("M12,2C7.6,2 4,5.6 4,10v12l3,-3 2.5,3 2.5,-3 2.5,3 2.5,-3 3,3V10c0,-4.4 -3.6,-8 -8,-8zM9,12a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3zM15,12a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3z") }
    val hourglass by lazy { draw("M6,2v6l4,4 -4,4v6h12v-6l-4,-4 4,-4V2zM16,16.5V20H8v-3.5l4,-4zM12,11.5l-4,-4V4h8v3.5z") }
    val stop by lazy { draw("M6,6h12v12H6z") }
    val palette by lazy { draw("M12,3a9,9 0,1 0,0 18c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3zM9.5,8a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3zM14.5,8a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3zM17.5,12a1.5,1.5 0,1 1,0 -3a1.5,1.5 0,1 1,0 3z") }
}

@Composable
fun PrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = CallGreen,
    onClick: () -> Unit,
) {
    Box(
        modifier.fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .pressable({ if (enabled) onClick() })
            .height(58.dp)
            .background(Brush.horizontalGradient(listOf(lerp(color, Color.White, 0.14f), color)), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun IconBadge(icon: ImageVector, color: Color) {
    Box(Modifier.size(40.dp).background(color, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(21.dp), tint = Color.White)
    }
}

@Composable
fun SettingRow(icon: ImageVector, color: Color, title: String, sub: String, onClick: () -> Unit) {
    val c = LocalDialColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, color)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontSize = 16.sp)
            Text(sub, color = c.textSecondary, fontSize = 12.sp, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.textSecondary)
    }
}

@Composable
fun SwitchRow(title: String, key: String, default: Boolean = true, sub: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (sub.isNotEmpty()) Text(sub, color = LocalDialColors.current.textSecondary, fontSize = 12.sp)
        }
        Switch(Prefs.bool(key, default), { Prefs.set(key, it) })
    }
}