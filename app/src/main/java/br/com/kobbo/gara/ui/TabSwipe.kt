package br.com.kobbo.gara.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import kotlin.math.abs

/**
 * Arrasto horizontal na barra de baixo para trocar de aba.
 *
 * O gesto é lido antes dos botões e do campo de endereço ([PointerEventPass.Initial]):
 * um toque continua sendo toque, mas assim que o dedo anda na horizontal o arrasto é da barra.
 */
fun Modifier.tabSwipeGesture(
    enabled: Boolean,
    onDrag: (Float) -> Unit,
    onEnd: (velocity: Float) -> Unit,
): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var totalX = 0f
        var totalY = 0f
        var dragging = false

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (dragging) {
                    change.consume()
                    onEnd(tracker.calculateVelocity().x)
                }
                break
            }
            val delta = change.positionChange()
            tracker.addPosition(change.uptimeMillis, change.position)
            if (!dragging) {
                totalX += delta.x
                totalY += delta.y
                when {
                    abs(totalX) > slop && abs(totalX) > abs(totalY) * 1.5f -> {
                        dragging = true
                        onDrag(totalX)
                        change.consume()
                    }
                    abs(totalY) > slop -> break // Movimento vertical: não é com a gente.
                }
            } else {
                onDrag(delta.x)
                change.consume()
            }
        }
    }
}

/**
 * O que aparece atrás da barra de endereço enquanto ela é arrastada: o nome da aba de
 * destino, ou "Nova aba" quando não há próxima.
 */
@Composable
fun SwipeHint(offset: Float, threshold: Float, nextLabel: String?, previousLabel: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val progress = (abs(offset) / threshold).coerceIn(0f, 1f)
    val goingNext = offset < 0
    val label = if (goingNext) nextLabel ?: "Nova aba" else previousLabel
    if (offset == 0f || label == null) return

    Box(modifier.fillMaxSize(), contentAlignment = if (goingNext) Alignment.CenterEnd else Alignment.CenterStart) {
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .alpha(progress),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!goingNext) {
                Icon(painterResource(R.drawable.ic_back), null, Modifier.size(18.dp), tint = colors.primary)
            }
            Text(
                label,
                modifier = Modifier.widthIn(max = 200.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (goingNext) {
                Icon(
                    painterResource(if (nextLabel == null) R.drawable.ic_plus else R.drawable.ic_forward),
                    null,
                    Modifier.size(18.dp),
                    tint = colors.primary,
                )
            }
        }
    }
}
