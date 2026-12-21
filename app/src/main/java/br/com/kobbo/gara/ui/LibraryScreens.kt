package br.com.kobbo.gara.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import br.com.kobbo.gara.ui.theme.GaraFonts
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.UrlInput
import br.com.kobbo.gara.data.DownloadItem
import br.com.kobbo.gara.data.LoginStore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val ptBR: Locale = Locale.forLanguageTag("pt-BR")

/** Moldura comum das telas da biblioteca: título, voltar e conteúdo em lista. */
@Composable
internal fun LibraryScaffold(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    top: @Composable () -> Unit = {},
    empty: String?,
    content: LazyListScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "Voltar")
            }
            Text(
                title,
                modifier = Modifier.weight(1f),
                fontSize = 28.sp,
                fontFamily = GaraFonts.Display,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.02).em,
                color = colors.onBackground,
            )
            actions()
        }
        top()
        Box(Modifier.weight(1f)) {
            if (empty != null) {
                Text(
                    empty,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    color = colors.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    letter: String,
    onClick: (() -> Unit)?,
    trailingIcon: Int,
    trailingDescription: String,
    onTrailing: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 60.dp)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text(letter, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 15.sp,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onTrailing, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(trailingIcon),
                contentDescription = trailingDescription,
                modifier = Modifier.size(18.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.06.em,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun dayLabel(time: Long): String = when {
    DateUtils.isToday(time) -> "HOJE"
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "ONTEM"
    else -> {
        val sameYear = Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.YEAR) ==
            Calendar.getInstance().get(Calendar.YEAR)
        val pattern = if (sameYear) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy"
        SimpleDateFormat(pattern, ptBR).format(Date(time)).uppercase(ptBR)
    }
}

private fun letterOf(text: String) = text.trim().take(1).uppercase(ptBR).ifEmpty { "·" }

// ---- Histórico ----

@Composable
fun HistoryScreen(vm: BrowserViewModel) {
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", ptBR) }

    LaunchedEffect(query) {
        delay(250)
        vm.refreshHistory(query)
    }

    LibraryScaffold(
        title = "Histórico",
        onClose = { vm.panel = null },
        actions = {
            if (vm.history.isNotEmpty() && query.isBlank()) {
                TextButton(onClick = { confirmClear = true }) { Text("Limpar") }
            }
        },
        top = {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Buscar no histórico") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )
        },
        empty = when {
            vm.history.isNotEmpty() -> null
            query.isNotBlank() -> "Nada encontrado no histórico."
            else -> "As páginas que você visitar aparecem aqui. Abas privadas não entram no histórico."
        },
    ) {
        vm.history.groupBy { dayLabel(it.visitedAt) }.forEach { (day, items) ->
            item(key = "day-$day") { SectionHeader(day) }
            items(items, key = { it.url }) { item ->
                LibraryRow(
                    title = item.title.ifBlank { UrlInput.displayHost(item.url) },
                    subtitle = "${timeFormat.format(Date(item.visitedAt))} · ${UrlInput.displayHost(item.url)}",
                    letter = letterOf(UrlInput.displayHost(item.url)),
                    onClick = { vm.openUrl(item.url) },
                    trailingIcon = R.drawable.ic_close,
                    trailingDescription = "Apagar do histórico",
                    onTrailing = { vm.deleteHistory(item.url) },
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Limpar todo o histórico?") },
            text = { Text("Isso apaga a lista de páginas visitadas deste aparelho. Não dá para desfazer.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmClear = false
                }) { Text("Limpar") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
        )
    }
}

// ---- Favoritos ----

@Composable
fun BookmarksScreen(vm: BrowserViewModel) {
    LibraryScaffold(
        title = "Favoritos",
        onClose = { vm.panel = null },
        empty = if (vm.bookmarks.isEmpty()) "Toque na estrela do menu para salvar uma página aqui." else null,
    ) {
        items(vm.bookmarks, key = { it.url }) { bookmark ->
            LibraryRow(
                title = bookmark.title.ifBlank { UrlInput.displayHost(bookmark.url) },
                subtitle = UrlInput.displayHost(bookmark.url),
                letter = letterOf(bookmark.title.ifBlank { UrlInput.displayHost(bookmark.url) }),
                onClick = { vm.openUrl(bookmark.url) },
                trailingIcon = R.drawable.ic_close,
                trailingDescription = "Remover dos favoritos",
                onTrailing = { vm.removeBookmark(bookmark.url) },
            )
        }
    }
}

// ---- Downloads ----

@Composable
fun DownloadsScreen(vm: BrowserViewModel) {
    LibraryScaffold(
        title = "Downloads",
        onClose = { vm.panel = null },
        empty = if (vm.downloads.isEmpty()) "Os arquivos que você baixar aparecem aqui e ficam na pasta Downloads." else null,
    ) {
        items(vm.downloads, key = { it.id }) { item ->
            DownloadRow(vm, item)
        }
    }
}

@Composable
private fun DownloadRow(vm: BrowserViewModel, item: DownloadItem) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    val live = vm.downloadProgress[item.id]
    val running = item.status == DownloadItem.RUNNING
    val bytes = live ?: item.bytes
    val fraction = if (item.total > 0) (bytes.toFloat() / item.total).coerceIn(0f, 1f) else null
    val status = when (item.status) {
        DownloadItem.RUNNING -> when {
            fraction != null -> "${size(bytes)} de ${size(item.total)} · ${(fraction * 100).toInt()}%"
            bytes > 0 -> "${size(bytes)} baixados"
            else -> "Começando…"
        }
        DownloadItem.PAUSED ->
            if (item.total > 0) "Pausado · ${size(bytes)} de ${size(item.total)}" else "Pausado · ${size(bytes)}"
        DownloadItem.FAILED -> "Falhou · toque em continuar para tentar de novo"
        else -> size(item.size)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (item.status == DownloadItem.DONE) Modifier.clickable { vm.openDownload(item) } else Modifier)
            .heightIn(min = 64.dp)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.name.substringAfterLast('.', "").take(3).uppercase(ptBR).ifEmpty { "·" },
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.name, fontSize = 15.sp, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (running || item.status == DownloadItem.PAUSED) {
                if (running && fraction == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
                } else {
                    LinearProgressIndicator(
                        progress = { fraction ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = if (running) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
            Text(
                status,
                fontSize = 13.sp,
                color = if (item.status == DownloadItem.FAILED) colors.error else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when (item.status) {
            DownloadItem.RUNNING -> SmallAction(R.drawable.ic_pause, "Pausar ${item.name}") { vm.pauseDownload(item) }
            DownloadItem.PAUSED, DownloadItem.FAILED ->
                SmallAction(R.drawable.ic_play, "Continuar ${item.name}") { vm.resumeDownload(item) }
        }
        SmallAction(
            R.drawable.ic_close,
            if (item.status == DownloadItem.DONE) "Remover ${item.name} da lista" else "Cancelar ${item.name}",
        ) { vm.removeDownload(item) }
    }
}

@Composable
private fun SmallAction(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Senhas salvas ----

@Composable
fun LoginsScreen(vm: BrowserViewModel) {
    var toDelete by remember { mutableStateOf<org.mozilla.geckoview.Autocomplete.LoginEntry?>(null) }
    LibraryScaffold(
        title = "Senhas salvas",
        onClose = { vm.panel = null },
        empty = if (vm.savedLogins.isEmpty()) {
            "Quando você entrar num site, o Gara pergunta se quer salvar a senha. Elas ficam criptografadas só neste aparelho."
        } else {
            null
        },
    ) {
        items(vm.savedLogins, key = { it.guid ?: "${it.origin}|${it.username}" }) { login ->
            val host = LoginStore.host(login.origin)
            LibraryRow(
                title = host,
                subtitle = login.username.ifBlank { "(sem usuário)" },
                letter = letterOf(host),
                onClick = null,
                trailingIcon = R.drawable.ic_close,
                trailingDescription = "Apagar senha de $host",
                onTrailing = { toDelete = login },
            )
        }
    }

    toDelete?.let { login ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar esta senha?") },
            text = { Text("A senha de ${login.username.ifBlank { "(sem usuário)" }} em ${LoginStore.host(login.origin)} será apagada do Gara.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteLogin(login)
                    toDelete = null
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}
