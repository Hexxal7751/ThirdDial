package com.thirddial.app.core.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.theme.CallGreen
import com.thirddial.app.core.theme.Headline
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.core.theme.MessageBlue
import com.thirddial.app.data.Prefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PulseRing(color: Color, size: Dp, startAt: Int = 0) {
    if (Prefs.int("motion", 100) == 0) return
    val loop = rememberInfiniteTransition(label = "pulse")
    val p by loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1700), initialStartOffset = StartOffset(startAt)), label = "p",
    )
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = 1f + p * 0.6f; scaleY = 1f + p * 0.6f; alpha = (1f - p) * 0.5f }
            .background(color, CircleShape)
    )
}

/** Springs its content in, one after another. */
@Composable
fun Drop(order: Int, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(order * 45L)
        progress.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
    }
    Box(
        Modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 110f
            scaleX = 0.7f + 0.3f * p
            scaleY = 0.7f + 0.3f * p
        }
    ) { content() }
}

/** Swipe right to call, left to message. */
@Composable
fun SwipeRow(onRight: () -> Unit, onLeft: () -> Unit, content: @Composable () -> Unit) {
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val right by rememberUpdatedState(onRight)
    val left by rememberUpdatedState(onLeft)
    val limit = with(LocalDensity.current) { 100.dp.toPx() }
    Box {
        Row(
            Modifier.matchParentSize().drawBehind {
                if (drag.value != 0f) {
                    drawRoundRect(if (drag.value > 0) CallGreen else MessageBlue, cornerRadius = CornerRadius(24.dp.toPx()))
                }
            }.padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Call, null,
                Modifier.graphicsLayer { alpha = if (drag.value > 0) 1f else 0f }, tint = Color.White,
            )
            Spacer(Modifier.weight(1f))
            Icon(Glyphs.chat, null, Modifier.graphicsLayer { alpha = if (drag.value < 0) 1f else 0f }, tint = Color.White)
        }
        Box(
            Modifier.offset { IntOffset(drag.value.roundToInt(), 0) }.pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (drag.value > limit * 0.7f) right() else if (drag.value < -limit * 0.7f) left()
                        scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { drag.snapTo((drag.value + amount).coerceIn(-limit, limit)) }
                }
            }
        ) { content() }
    }
}

/** One UI style header that shrinks away as the list scrolls. */
@Composable
fun BigTitle(title: String, state: LazyListState) {
    Box(
        Modifier.fillMaxWidth().height(150.dp).graphicsLayer {
            val gone = if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset / size.height else 1f
            alpha = (1f - gone * 1.4f).coerceIn(0f, 1f)
            scaleX = 1f - gone * 0.25f
            scaleY = 1f - gone * 0.25f
            translationY = gone * size.height * 0.4f
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(title, fontFamily = Headline, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 42.sp)
    }
}

@Composable
fun BoxScope.ToTop(state: LazyListState) {
    val colors = LocalDialColors.current
    val scope = rememberCoroutineScope()
    val show by remember { derivedStateOf { state.firstVisibleItemIndex > 4 } }
    AnimatedVisibility(
        show, Modifier.align(Alignment.BottomCenter).padding(bottom = NavSpace),
        enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = scaleOut() + fadeOut(),
    ) {
        RoundButton("Top", colors.keyTop, Icons.Filled.KeyboardArrowUp, 44.dp, caption = false, tint = colors.textPrimary) {
            scope.launch { state.animateScrollToItem(0) }
        }
    }
}

@Composable
fun BoxScope.FastScroller(letters: List<Char>, onPick: (Char) -> Unit) {
    val colors = LocalDialColors.current
    var active by remember { mutableStateOf<Char?>(null) }
    var height by remember { mutableIntStateOf(1) }
    val list by rememberUpdatedState(letters)
    val pick by rememberUpdatedState(onPick)
    Column(
        Modifier.align(Alignment.CenterEnd).width(18.dp).onSizeChanged { height = it.height }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { active = null },
                    onDragCancel = { active = null },
                ) { change, _ ->
                    if (list.isNotEmpty()) {
                        val index = (change.position.y / height * list.size).toInt().coerceIn(0, list.lastIndex)
                        if (list[index] != active) {
                            active = list[index]
                            pick(list[index])
                        }
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { Text("$it", color = colors.textSecondary, fontSize = 10.sp, lineHeight = 15.sp) }
    }
    active?.let {
        Box(Modifier.align(Alignment.Center).size(88.dp).background(colors.highest, CircleShape), Alignment.Center) {
            Text("$it", fontSize = 40.sp, lineHeight = 48.sp)
        }
    }
}

/** Bottom sheet that bounces up, as in One UI. */
@Composable
fun BoxScope.Sheet(
    show: Boolean,
    title: String,
    options: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val colors = LocalDialColors.current
    AnimatedVisibility(show, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onDismiss))
    }
    AnimatedVisibility(
        show, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = 420f)) { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = NavSpace)
                .background(colors.highest, RoundedCornerShape(28.dp)).padding(vertical = 12.dp)
        ) {
            Text(title, Modifier.padding(horizontal = 24.dp, vertical = 10.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            options.forEach {
                Text(it, Modifier.fillMaxWidth().clickable { onPick(it) }.padding(horizontal = 24.dp, vertical = 16.dp), fontSize = 17.sp)
            }
        }
    }
}