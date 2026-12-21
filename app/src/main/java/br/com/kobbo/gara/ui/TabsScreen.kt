package br.com.kobbo.gara.ui

import androidx.compose.foundation.Image
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import br.com.kobbo.gara.ui.theme.GaraFonts
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Tab

@Composable
fun TabsScreen(vm: BrowserViewModel) {
    val colors = MaterialTheme.colorScheme
    var showPrivate by remember { mutableStateOf(vm.current?.isPrivate == true) }
    val list = vm.tabs.filter { it.isPrivate == showPrivate }
    val normalCount = vm.tabs.count { !it.isPrivate }
    val privateCount = vm.tabs.count { it.isPrivate }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun closeWithUndo(tab: Tab) {
        vm.close(tab)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "Aba fechada",
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) vm.undoClose()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            // Impede que toques passem para a página por baixo.
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Text(
            "Abas",
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
            fontFamily = GaraFonts.Display,
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.02).em,
            color = colors.onBackground,
        )

        // Normais / Privadas
        Row(
            Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(colors.surfaceVariant)
                .padding(4.dp)
        ) {
            Segment("Normais · $normalCount", selected = !showPrivate, Modifier.weight(1f)) { showPrivate = false }
            Segment("Privadas · $privateCount", selected = showPrivate, Modifier.weight(1f)) { showPrivate = true }
        }

        Box(Modifier.weight(1f)) {
            if (list.isEmpty()) {
                Text(
                    if (showPrivate) "Nenhuma aba privada aberta." else "Nenhuma aba aberta.",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    color = colors.onSurfaceVariant,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list, key = { it.id }) { tab ->
                        SwipeToClose(
                            onClose = { closeWithUndo(tab) },
                            modifier = Modifier.animateItem(),
                        ) {
                            TabCard(
                                tab = tab,
                                selected = tab.id == vm.currentId,
                                onOpen = { vm.select(tab) },
                                onClose = { closeWithUndo(tab) },
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp),
            )
        }

        HorizontalDivider(color = colors.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { vm.closeAll(showPrivate) }, enabled = list.isNotEmpty()) {
                Text("Fechar todas", fontSize = 15.sp, color = colors.onSurfaceVariant)
            }
            FloatingActionButton(
                onClick = {
                    vm.newTab(isPrivate = showPrivate)
                    vm.panel = null
                },
                shape = CircleShape,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Icon(painterResource(R.drawable.ic_plus), contentDescription = "Nova aba")
            }
            TextButton(onClick = { vm.panel = null }) {
                Text("Pronto", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.surface else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun TabCard(tab: Tab, selected: Boolean, onOpen: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .then(
                if (selected) Modifier.border(2.dp, colors.primary, RoundedCornerShape(20.dp))
                else Modifier
            )
            .clickable(onClick = onOpen)
            .padding(6.dp)
    ) {
        Row(
            Modifier.padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tab.label,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = colors.onSurface,
            )
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Fechar aba ${tab.label}",
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        // Miniatura da página; sem ela, a inicial do domínio.
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val thumbnail = tab.thumbnail
            if (thumbnail != null && !tab.isHome) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                )
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (tab.isHome) "+" else tab.host.take(1).uppercase(),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                if (!tab.isHome) {
                    Spacer(Modifier.height(4.dp))
                    Text(tab.host, fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Arrastar o cartão para qualquer lado fecha a aba. Passando de 40% da largura,
 * ou num puxão rápido, o cartão sai da tela; antes disso, volta ao lugar.
 */
@Composable
private fun SwipeToClose(onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    var width by remember { mutableIntStateOf(1) }

    Box(
        modifier
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationX = offset.value
                alpha = 1f - (abs(offset.value) / width).coerceIn(0f, 1f) * 0.8f
            }
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        val value = offset.value
                        val fling = 1500f
                        val out = abs(value) > width * 0.4f ||
                            (value > 0 && velocity > fling) || (value < 0 && velocity < -fling)
                        scope.launch {
                            if (out) {
                                val direction = if (value >= 0) 1f else -1f
                                offset.animateTo(direction * width * 1.2f, tween(150))
                                close()
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + dragAmount) }
                    },
                )
            }
    ) {
        content()
    }
}
