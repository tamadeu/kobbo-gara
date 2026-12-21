package br.com.kobbo.gara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import kotlin.math.abs
import br.com.kobbo.gara.ui.theme.GaraFonts
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel

@Composable
fun BottomBar(
    vm: BrowserViewModel,
    modifier: Modifier = Modifier,
    swipeOffset: Float = 0f,
    swipeThreshold: Float = 1f,
    onSwipe: (Float) -> Unit = {},
    onSwipeEnd: (Float) -> Unit = {},
) {
    val tab = vm.current
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current

    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue("")) }

    // Fora da edição, a barra mostra só o domínio da página.
    LaunchedEffect(tab?.id, tab?.url, editing) {
        if (!editing) text = TextFieldValue(if (tab == null || tab.isHome) "" else tab.host)
    }

    Surface(modifier = modifier, color = colors.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                // Fica acima do teclado ou da barra de navegação, o que for mais alto.
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                // Arrastar para os lados troca de aba; na última, para a esquerda abre uma nova.
                .tabSwipeGesture(enabled = !editing && tab != null, onDrag = onSwipe, onEnd = onSwipeEnd)
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            ProgressLine(visible = tab?.loading == true, fraction = (tab?.progress ?: 0) / 100f)

            // Barra de endereço, que desliza junto com o dedo ao trocar de aba
            Box(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
            SwipeHint(
                offset = swipeOffset,
                threshold = swipeThreshold,
                nextLabel = vm.neighbor(1)?.label,
                previousLabel = vm.neighbor(-1)?.label,
                modifier = Modifier.matchParentSize(),
            )
            Row(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = swipeOffset
                        alpha = 1f - (abs(swipeOffset) / (swipeThreshold * 3f)).coerceIn(0f, 0.6f)
                    }
                    .clip(RoundedCornerShape(50))
                    .background(colors.surfaceVariant)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val showLock = !editing && tab != null && !tab.isHome && tab.isSecure
                Icon(
                    painterResource(if (showLock) R.drawable.ic_lock else R.drawable.ic_search),
                    contentDescription = if (showLock) "Conexão segura" else null,
                    modifier = Modifier.size(18.dp),
                    tint = if (showLock) colors.onSurface else colors.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = GaraFonts.Sans,
                        fontSize = 15.sp,
                        fontWeight = if (editing) FontWeight.Normal else FontWeight.Medium,
                        color = colors.onSurface,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                        autoCorrectEnabled = false,
                    ),
                    keyboardActions = KeyboardActions(onGo = {
                        if (text.text.isNotBlank()) vm.load(text.text)
                        focusManager.clearFocus()
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Barra de endereço" }
                        .onFocusChanged { state ->
                            if (state.isFocused && !editing) {
                                val full = tab?.url?.takeUnless { tab.isHome }.orEmpty()
                                text = TextFieldValue(full, TextRange(0, full.length))
                            }
                            editing = state.isFocused
                        },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (text.text.isEmpty()) {
                                Text(
                                    "Pesquise ou digite um endereço",
                                    fontSize = 15.sp,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            inner()
                        }
                    },
                )
                // Leitor de página: aparece quando a página parece um artigo.
                if (!editing && tab != null && !tab.isHome && (tab.readerable || tab.readerActive)) {
                    IconButton(onClick = { vm.toggleReader(tab) }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_reader),
                            contentDescription = if (tab.readerActive) "Sair do leitor" else "Abrir no leitor",
                            modifier = Modifier.size(20.dp),
                            tint = if (tab.readerActive) colors.primary else LocalContentColor.current,
                        )
                    }
                }
                when {
                    editing && text.text.isNotEmpty() ->
                        BarIcon(R.drawable.ic_close, "Limpar") { text = TextFieldValue("") }
                    !editing && tab != null && !tab.isHome ->
                        BarIcon(
                            if (tab.loading) R.drawable.ic_close else R.drawable.ic_reload,
                            if (tab.loading) "Parar carregamento" else "Recarregar",
                        ) { vm.reloadOrStop() }
                }
            }
            }

            // Botões
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolbarIcon(R.drawable.ic_back, "Voltar", enabled = tab?.canGoBack == true) { vm.goBack() }
                ToolbarIcon(R.drawable.ic_forward, "Avançar", enabled = tab?.canGoForward == true) { vm.goForward() }
                ToolbarIcon(
                    R.drawable.ic_home,
                    "Início",
                    tint = if (tab?.isHome != false) colors.primary else null,
                ) { vm.goHome() }
                val count = vm.tabs.count { it.isPrivate == (tab?.isPrivate ?: false) }
                IconButton(
                    onClick = { vm.openPanel(Panel.TABS) },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Abas abertas: $count" },
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .border(1.9.dp, LocalContentColor.current, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (count > 99) "∞" else count.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                ToolbarIcon(R.drawable.ic_more, "Menu") { vm.showMenu = true }
            }
        }
    }
}

@Composable
private fun ProgressLine(visible: Boolean, fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        if (visible) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun BarIcon(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(painterResource(icon), description, Modifier.size(20.dp))
    }
}

@Composable
private fun ToolbarIcon(
    icon: Int,
    description: String,
    enabled: Boolean = true,
    tint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        if (tint != null) {
            Icon(painterResource(icon), description, Modifier.size(22.dp), tint = tint)
        } else {
            Icon(painterResource(icon), description, Modifier.size(22.dp))
        }
    }
}
