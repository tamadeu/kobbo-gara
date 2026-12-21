package br.com.kobbo.gara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import br.com.kobbo.gara.ui.theme.GaraFonts
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel
import br.com.kobbo.gara.browser.Tab
import br.com.kobbo.gara.browser.UrlInput

private data class Shortcut(val label: String, val url: String)

// Atalhos fixos por enquanto; depois viram editáveis.
private val shortcuts = listOf(
    Shortcut("Wikipédia", "https://pt.wikipedia.org"),
    Shortcut("GitHub", "https://github.com"),
    Shortcut("MDN", "https://developer.mozilla.org/pt-BR/"),
    Shortcut("GeckoView", "https://mozilla.github.io/geckoview/"),
)

@Composable
fun NewTabPage(vm: BrowserViewModel, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val current = vm.current
    val isPrivate = current?.isPrivate == true
    val recent = vm.tabs
        .filter { it !== current && !it.isHome && it.isPrivate == isPrivate }
        .takeLast(4)
        .reversed()

    Column(
        modifier
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // Cabeçalho
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "gara",
                fontFamily = GaraFonts.Display,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.03).em,
            )
            Spacer(Modifier.size(8.dp))
            Text("da Kobbo", fontSize = 13.sp, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            vm.account.profile?.let { profile ->
                AccountAvatar(
                    profile.initial,
                    size = 36,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clip(CircleShape)
                        .clickable(onClickLabel = "Conta Kobbo de ${profile.displayName}") {
                            vm.openPanel(Panel.SETTINGS)
                        },
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(if (isPrivate) R.drawable.ic_private else R.drawable.ic_shield),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.primary,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    if (isPrivate) "Aba privada" else "Protegido",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onPrimaryContainer,
                )
            }
        }

        if (vm.extension.dataSaverActive) {
            Text(
                "Economia de dados ligada: imagens, vídeos e fontes dos sites não são carregados.",
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
            )
        }

        Text(
            if (isPrivate) "Nada desta aba\nfica salvo." else "Para onde você\nquer ir agora?",
            fontFamily = GaraFonts.Display,
            fontSize = 34.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.02).em,
            color = colors.onBackground,
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel("ATALHOS")
            // Os favoritos viram os atalhos; sem favoritos, mostra uma lista inicial.
            val tiles = vm.bookmarks.take(8).map { Shortcut(it.title.ifBlank { UrlInput.displayHost(it.url) }, it.url) }
                .ifEmpty { shortcuts }
            tiles.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { shortcut ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            ShortcutTile(shortcut) { vm.load(shortcut.url) }
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (recent.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("CONTINUAR")
                recent.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { tab -> RecentCard(tab, Modifier.weight(1f)) { vm.select(tab) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.06.em,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ShortcutTile(shortcut: Shortcut, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                shortcut.label.take(1),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
        }
        Text(
            shortcut.label,
            modifier = Modifier.width(72.dp),
            fontSize = 12.sp,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RecentCard(tab: Tab, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tab.host.take(1).uppercase(),
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            tab.label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = colors.onSurface,
        )
        Text(tab.host, fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 1)
    }
}
