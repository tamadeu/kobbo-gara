package br.com.kobbo.gara.ui

import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel
import br.com.kobbo.gara.browser.Tab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickAction(R.drawable.ic_forward, "Avançar", enabled = tab.canGoForward) {
                    vm.goForward(); onDismiss()
                }
                QuickAction(R.drawable.ic_reload, "Recarregar", enabled = !tab.isHome) {
                    vm.reloadOrStop(); onDismiss()
                }
                val saved = vm.isBookmarked(tab.url)
                QuickAction(
                    if (saved) R.drawable.ic_star_filled else R.drawable.ic_star,
                    if (saved) "Favorito" else "Favoritar",
                    enabled = !tab.isHome,
                ) {
                    vm.toggleBookmark(tab)
                }
                QuickAction(R.drawable.ic_share, "Compartilhar", enabled = !tab.isHome) {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, tab.url)
                        .putExtra(Intent.EXTRA_SUBJECT, tab.title)
                    context.startActivity(Intent.createChooser(send, null))
                    onDismiss()
                }
            }

            Column(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.background)
                    .padding(vertical = 4.dp)
            ) {
                if (!tab.isHome && (tab.readerable || tab.readerActive)) {
                    MenuRow(R.drawable.ic_listen, "Ouvir esta página", onClick = { vm.listen(tab) })
                }
                MenuRow(R.drawable.ic_private, "Nova aba privada", onClick = {
                    vm.newTab(isPrivate = true); onDismiss()
                })
                MenuRow(R.drawable.ic_plus, "Nova aba", onClick = {
                    vm.newTab(isPrivate = false); onDismiss()
                })
            }

            Column(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.background)
                    .padding(vertical = 4.dp)
            ) {
                MenuRow(R.drawable.ic_bookmark, "Favoritos", onClick = { vm.openPanel(Panel.BOOKMARKS) })
                MenuRow(R.drawable.ic_history, "Histórico", onClick = { vm.openPanel(Panel.HISTORY) })
                MenuRow(R.drawable.ic_download, "Downloads", onClick = { vm.openPanel(Panel.DOWNLOADS) })
                MenuRow(R.drawable.ic_key, "Senhas salvas", onClick = { vm.openPanel(Panel.LOGINS) })
                MenuRow(R.drawable.ic_settings, "Configurações", onClick = { vm.openPanel(Panel.SETTINGS) })
            }

            Column(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.background)
                    .padding(vertical = 4.dp)
            ) {
                if (vm.settings.adBlock && !tab.isHome && tab.host.isNotBlank()) {
                    val blocking = tab.host !in vm.settings.adBlockAllowed
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .toggleable(
                                value = blocking,
                                role = Role.Switch,
                                onValueChange = { vm.setAdBlockForSite(tab.host, it) },
                            )
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(20.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(14.dp))
                        Text("Bloquear anúncios neste site", Modifier.weight(1f), fontSize = 15.sp, color = colors.onSurface)
                        Switch(checked = blocking, onCheckedChange = null)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .toggleable(
                            value = tab.desktopMode,
                            enabled = !tab.isHome,
                            role = Role.Switch,
                            onValueChange = { vm.setDesktopMode(tab, it) },
                        )
                        .padding(horizontal = 16.dp)
                        .alpha(if (tab.isHome) 0.45f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_desktop), null, Modifier.size(20.dp), tint = colors.onSurface)
                    Spacer(Modifier.width(14.dp))
                    Text("Versão para computador", Modifier.weight(1f), fontSize = 15.sp, color = colors.onSurface)
                    Switch(checked = tab.desktopMode, onCheckedChange = null, enabled = !tab.isHome)
                }
            }
        }
    }
}

@Composable
private fun QuickAction(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(6.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = colors.onSurface)
        }
        Text(label, fontSize = 12.sp, color = colors.onSurface)
    }
}

@Composable
private fun MenuRow(icon: Int, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.onSurface)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, color = colors.onSurface)
    }
}
