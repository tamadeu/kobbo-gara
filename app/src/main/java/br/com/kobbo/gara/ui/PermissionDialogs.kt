package br.com.kobbo.gara.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import br.com.kobbo.gara.browser.AndroidPermissionRequest
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.SitePermissionRequest
import br.com.kobbo.gara.browser.UrlInput
import org.mozilla.geckoview.GeckoSession.PermissionDelegate

/** Pergunta, um de cada vez, o que os sites pedem: localização, notificações, câmera, microfone. */
@Composable
fun SitePermissionHost(vm: BrowserViewModel) {
    val request = vm.sitePermissions.firstOrNull() ?: return
    val host = UrlInput.displayHost(request.uri).ifBlank { "Este site" }

    val (question, detail) = when (request) {
        is SitePermissionRequest.Content -> when (request.permission.permission) {
            PermissionDelegate.PERMISSION_GEOLOCATION ->
                "$host quer saber sua localização" to "O site recebe onde você está agora."
            PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION ->
                "$host quer enviar notificações" to "Os avisos aparecem na barra de notificações do Android."
            else ->
                "$host quer acessar dados de outro site" to "Isso é comum em logins e conteúdos incorporados."
        }
        is SitePermissionRequest.Media -> {
            val camera = !request.video.isNullOrEmpty()
            val mic = !request.audio.isNullOrEmpty()
            val what = when {
                camera && mic -> "sua câmera e seu microfone"
                camera -> "sua câmera"
                else -> "seu microfone"
            }
            "$host quer usar $what" to "O acesso vale só enquanto a página estiver aberta."
        }
    }

    fun answer(allow: Boolean) = when (request) {
        is SitePermissionRequest.Content -> vm.answerContentPermission(request, allow)
        is SitePermissionRequest.Media -> vm.answerMediaPermission(request, allow)
    }

    AlertDialog(
        onDismissRequest = { answer(false) },
        title = { Text(question) },
        text = { Text(detail) },
        confirmButton = { TextButton(onClick = { answer(true) }) { Text("Permitir") } },
        dismissButton = { TextButton(onClick = { answer(false) }) { Text("Bloquear") } },
    )
}

/** Pede ao Android as permissões que o Gara precisa para atender um site. */
@Composable
fun AndroidPermissionHost(vm: BrowserViewModel) {
    var active by remember { mutableStateOf<AndroidPermissionRequest?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val request = active ?: return@rememberLauncherForActivityResult
        active = null
        vm.finishAndroidPermissions(request, result.isNotEmpty() && result.values.all { it })
    }
    val next = vm.androidPermissions.firstOrNull()
    LaunchedEffect(next) {
        if (next != null && active == null) {
            active = next
            launcher.launch(next.permissions)
        }
    }
}
