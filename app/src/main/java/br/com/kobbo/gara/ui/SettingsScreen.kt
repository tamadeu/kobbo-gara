package br.com.kobbo.gara.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.BuildConfig
import br.com.kobbo.gara.R
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel
import br.com.kobbo.gara.browser.UrlInput
import br.com.kobbo.gara.data.DataSaverMode
import br.com.kobbo.gara.data.SearchEngine
import br.com.kobbo.gara.data.ThemeMode
import br.com.kobbo.gara.data.TrackingLevel
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission

@Composable
fun SettingsScreen(vm: BrowserViewModel) {
    val settings = vm.settings
    var confirmClear by remember { mutableStateOf(false) }

    var confirmSignOut by remember { mutableStateOf(false) }

    LibraryScaffold(title = "Configurações", onClose = { vm.panel = null }, empty = null) {
        item { SectionHeader("CONTA KOBBO") }
        item { AccountCard(vm, onSignOut = { confirmSignOut = true }) }

        item { SectionHeader("BUSCA") }
        items(SearchEngine.entries) { engine ->
            ChoiceRow(engine.label, null, settings.searchEngine == engine) { settings.updateSearchEngine(engine) }
        }

        item { SectionHeader("APARÊNCIA") }
        items(ThemeMode.entries) { mode ->
            ChoiceRow(mode.label, null, settings.theme == mode) { vm.setTheme(mode) }
        }
        item {
            SwitchRow(
                "Esconder a barra ao rolar",
                "A barra de baixo some quando você desce a página e volta quando sobe.",
                settings.hideToolbarOnScroll,
            ) { settings.updateHideToolbarOnScroll(it) }
        }
        item {
            SwitchRow(
                "Puxar para atualizar",
                "No topo da página, arraste para baixo para recarregar.",
                settings.pullToRefresh,
            ) { settings.updatePullToRefresh(it) }
        }

        item { SectionHeader("ANÚNCIOS") }
        item {
            val domains = vm.extension.adListDomains
            SwitchRow(
                "Bloquear anúncios",
                if (settings.adBlock && domains > 0) {
                    "Usa a lista EasyList, com $domains domínios. Dá para desligar em um site pelo menu."
                } else {
                    "Usa a lista EasyList, baixada pelo aparelho e atualizada toda semana."
                },
                settings.adBlock,
            ) { vm.setAdBlock(it) }
        }
        if (settings.adBlock) {
            item { NavRow("Atualizar a lista agora", null) { vm.extension.updateAdList() } }
        }
        if (settings.adBlockAllowed.isNotEmpty()) {
            item { SectionHeader("SITES SEM BLOQUEIO") }
            items(settings.adBlockAllowed.sorted()) { host ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(host, Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
                    IconButton(onClick = { vm.setAdBlockForSite(host, true) }, modifier = Modifier.size(44.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = "Voltar a bloquear anúncios em $host",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { SectionHeader("ECONOMIA DE DADOS") }
        item {
            Text(
                "Imagens, vídeos e fontes dos sites deixam de ser baixados. O texto e o leitor de página continuam.",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(DataSaverMode.entries) { mode ->
            ChoiceRow(mode.label, null, settings.dataSaver == mode) { vm.setDataSaver(mode) }
        }

        item { SectionHeader("PROTEÇÃO CONTRA RASTREADORES") }
        items(TrackingLevel.entries) { level ->
            ChoiceRow(level.label, level.description, settings.tracking == level) { vm.setTracking(level) }
        }

        item { SectionHeader("PRIVACIDADE") }
        item {
            NavRow("Permissões dos sites", "Localização, notificações e acesso a dados") {
                vm.openPanel(Panel.SITE_PERMISSIONS)
            }
        }
        item { NavRow("Senhas salvas", null) { vm.openPanel(Panel.LOGINS) } }
        item { NavRow("Limpar dados de navegação", "Histórico, cookies, cache e mais") { confirmClear = true } }

        item { SectionHeader("GERAL") }
        item { DefaultBrowserRow() }

        item { SectionHeader("SOBRE") }
        item {
            InfoRow(
                "Gara ${BuildConfig.VERSION_NAME}",
                "Da Kobbo. Motor GeckoView ${org.mozilla.geckoview.BuildConfig.MOZ_APP_VERSION}, da Mozilla.",
            )
        }
    }

    if (confirmClear) ClearDataDialog(vm) { confirmClear = false }
    if (confirmSignOut) SignOutDialog(vm) { confirmSignOut = false }
}

@Composable
private fun AccountCard(vm: BrowserViewModel, onSignOut: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val profile = vm.account.profile
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (profile == null) {
            Text(
                "Entre com a Conta Kobbo para usar a mesma conta no Gara e nos produtos Kobbo, " +
                    "como o Kobbo Search. Os sites Kobbo abertos no Gara já entram com ela.",
                fontSize = 14.sp,
                color = colors.onSurfaceVariant,
            )
            Button(onClick = { vm.signIn() }, modifier = Modifier.fillMaxWidth()) {
                Text("Entrar com a Conta Kobbo")
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountAvatar(profile.initial, size = 48)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.displayName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    profile.email?.let { Text(it, fontSize = 13.sp, color = colors.onSurfaceVariant) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.openUrl(vm.account.accountUrl) }, modifier = Modifier.weight(1f)) {
                    Text("Gerenciar conta")
                }
                OutlinedButton(onClick = onSignOut, modifier = Modifier.weight(1f)) {
                    Text("Sair")
                }
            }
        }
    }
}

/** Círculo com a inicial do nome, no azul da Kobbo. */
@Composable
fun AccountAvatar(initial: String, size: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            fontSize = (size * 0.42f).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun SignOutDialog(vm: BrowserViewModel, onDone: () -> Unit) {
    var everywhere by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Sair da Conta Kobbo?") },
        text = {
            Column {
                Text("O Gara deixa de usar a sua conta. Favoritos, histórico e senhas continuam no aparelho.")
                Spacer(Modifier.height(8.dp))
                CheckRow("Sair também dos sites Kobbo abertos no Gara", everywhere) { everywhere = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.signOut(everywhere)
                onDone()
            }) { Text("Sair") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancelar") } },
    )
}

@Composable
fun SitePermissionsScreen(vm: BrowserViewModel) {
    LaunchedEffect(Unit) { vm.refreshSitePermissions() }
    val grouped = vm.savedSitePermissions.groupBy { UrlInput.displayHost(it.uri).ifBlank { it.uri } }

    LibraryScaffold(
        title = "Permissões dos sites",
        onClose = { vm.openPanel(Panel.SETTINGS) },
        empty = if (grouped.isEmpty()) {
            "Quando você permitir ou bloquear algo para um site, a decisão aparece aqui para você mudar."
        } else {
            null
        },
    ) {
        grouped.forEach { (host, permissions) ->
            item(key = "host-$host") { SectionHeader(host.uppercase()) }
            items(permissions, key = { "${it.uri}|${it.permission}" }) { permission ->
                PermissionRow(vm, permission)
            }
        }
    }
}

@Composable
private fun PermissionRow(vm: BrowserViewModel, permission: ContentPermission) {
    val colors = MaterialTheme.colorScheme
    val allowed = permission.value == ContentPermission.VALUE_ALLOW
    val label = when (permission.permission) {
        PermissionDelegate.PERMISSION_GEOLOCATION -> "Localização"
        PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notificações"
        PermissionDelegate.PERMISSION_STORAGE_ACCESS -> "Acesso a dados de outro site"
        else -> "Outra permissão"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = colors.onBackground)
            Text(if (allowed) "Permitida" else "Bloqueada", fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        Switch(
            checked = allowed,
            onCheckedChange = { on ->
                vm.setSitePermission(permission, if (on) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
            },
        )
        IconButton(
            onClick = { vm.setSitePermission(permission, ContentPermission.VALUE_PROMPT) },
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = "Esquecer: o site vai perguntar de novo",
                modifier = Modifier.size(18.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ClearDataDialog(vm: BrowserViewModel, onDone: () -> Unit) {
    var history by remember { mutableStateOf(true) }
    var siteData by remember { mutableStateOf(true) }
    var cache by remember { mutableStateOf(true) }
    var permissions by remember { mutableStateOf(false) }
    var downloads by remember { mutableStateOf(false) }
    var tabs by remember { mutableStateOf(false) }
    val anything = history || siteData || cache || permissions || downloads || tabs

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Limpar dados de navegação") },
        text = {
            Column {
                CheckRow("Histórico", history) { history = it }
                CheckRow("Cookies e dados dos sites (sai das contas)", siteData) { siteData = it }
                CheckRow("Imagens e arquivos em cache", cache) { cache = it }
                CheckRow("Permissões dos sites", permissions) { permissions = it }
                CheckRow("Lista de downloads (os arquivos ficam)", downloads) { downloads = it }
                CheckRow("Abas abertas", tabs) { tabs = it }
            }
        },
        confirmButton = {
            TextButton(enabled = anything, onClick = {
                vm.clearBrowsingData(history, siteData, cache, permissions, downloads, tabs)
                onDone()
            }) { Text("Apagar") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancelar") } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

@Composable
private fun ChoiceRow(label: String, description: String?, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 15.sp, color = colors.onBackground)
            if (description != null) Text(description, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 15.sp, color = colors.onBackground)
            Text(description, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun NavRow(label: String, description: String?, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.7f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 15.sp, color = colors.onBackground)
            if (description != null) Text(description, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        if (enabled) {
            Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoRow(label: String, description: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, fontSize = 15.sp, color = colors.onBackground)
        Text(description, fontSize = 13.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun DefaultBrowserRow() {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(isDefaultBrowser(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = isDefaultBrowser(context)
    }
    NavRow(
        label = if (isDefault) "O Gara é o seu navegador padrão" else "Tornar o Gara o navegador padrão",
        description = if (isDefault) null else "Links de outros apps passam a abrir aqui",
        enabled = !isDefault,
    ) {
        val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
        } else {
            null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleManager != null &&
            roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)
        ) {
            launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
        } else {
            launcher.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
    }
}

private fun isDefaultBrowser(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
            return roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
        }
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
    val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return info?.activityInfo?.packageName == context.packageName
}
