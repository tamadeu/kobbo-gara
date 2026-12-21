package br.com.kobbo.gara.ui

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.PendingPrompt
import br.com.kobbo.gara.data.LoginStore
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AuthPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ButtonPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import java.util.Calendar
import java.util.Locale

/** Mostra o primeiro pedido da página que espera resposta. */
@Composable
fun PromptHost(vm: BrowserViewModel) {
    val pending = vm.prompts.firstOrNull() ?: return
    when (pending) {
        is PendingPrompt.Alert -> AlertPromptDialog(vm, pending)
        is PendingPrompt.Button -> ButtonPromptDialog(vm, pending)
        is PendingPrompt.Text -> TextPromptDialog(vm, pending)
        is PendingPrompt.Auth -> AuthPromptDialog(vm, pending)
        is PendingPrompt.Choice -> ChoicePromptDialog(vm, pending)
        is PendingPrompt.Color -> ColorPromptDialog(vm, pending)
        is PendingPrompt.DateTime -> DateTimePromptEffect(vm, pending)
        is PendingPrompt.File -> FilePromptEffect(vm, pending)
        is PendingPrompt.Repost -> AllowDenyDialog(
            title = "Reenviar os dados?",
            message = "Esta página vai enviar de novo as informações do formulário.",
            allowLabel = "Reenviar",
            denyLabel = "Cancelar",
            onAnswer = { vm.answer(pending, pending.prompt.confirm(it)) },
        )
        is PendingPrompt.BeforeUnload -> AllowDenyDialog(
            title = "Sair desta página?",
            message = "O que você preencheu aqui pode se perder.",
            allowLabel = "Sair",
            denyLabel = "Ficar",
            onAnswer = { vm.answer(pending, pending.prompt.confirm(it)) },
        )
        is PendingPrompt.LoginSave -> LoginSaveDialog(vm, pending)
        is PendingPrompt.LoginSelect -> LoginSelectDialog(vm, pending)
    }
}

@Composable
private fun AlertPromptDialog(vm: BrowserViewModel, p: PendingPrompt.Alert) {
    val dismiss = { vm.answer(p, p.prompt.dismiss()) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = p.prompt.title?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        text = { Text(p.prompt.message.orEmpty()) },
        confirmButton = { TextButton(onClick = dismiss) { Text("OK") } },
    )
}

@Composable
private fun ButtonPromptDialog(vm: BrowserViewModel, p: PendingPrompt.Button) {
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.prompt.dismiss()) },
        title = p.prompt.title?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        text = { Text(p.prompt.message.orEmpty()) },
        confirmButton = {
            TextButton(onClick = { vm.answer(p, p.prompt.confirm(ButtonPrompt.Type.POSITIVE)) }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = { vm.answer(p, p.prompt.confirm(ButtonPrompt.Type.NEGATIVE)) }) { Text("Cancelar") }
        },
    )
}

@Composable
private fun TextPromptDialog(vm: BrowserViewModel, p: PendingPrompt.Text) {
    var value by remember(p) { mutableStateOf(p.prompt.defaultValue.orEmpty()) }
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.prompt.dismiss()) },
        title = p.prompt.title?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                p.prompt.message?.takeIf { it.isNotBlank() }?.let { Text(it) }
                OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { vm.answer(p, p.prompt.confirm(value)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = { vm.answer(p, p.prompt.dismiss()) }) { Text("Cancelar") } },
    )
}

@Composable
private fun AuthPromptDialog(vm: BrowserViewModel, p: PendingPrompt.Auth) {
    val options = p.prompt.authOptions
    val onlyPassword = options.flags and AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0
    var user by remember(p) { mutableStateOf(options.username.orEmpty()) }
    var pass by remember(p) { mutableStateOf(options.password.orEmpty()) }
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.prompt.dismiss()) },
        title = { Text(p.prompt.title?.takeIf { it.isNotBlank() } ?: "Entrar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                p.prompt.message?.takeIf { it.isNotBlank() }?.let { Text(it) }
                if (!onlyPassword) {
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Usuário") },
                        singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Senha") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val response = if (onlyPassword) p.prompt.confirm(pass) else p.prompt.confirm(user, pass)
                vm.answer(p, response)
            }) { Text("Entrar") }
        },
        dismissButton = { TextButton(onClick = { vm.answer(p, p.prompt.dismiss()) }) { Text("Cancelar") } },
    )
}

/** Uma opção do <select> já achatada, com os grupos (<optgroup>) virando cabeçalhos. */
private data class ChoiceRow(val choice: ChoicePrompt.Choice?, val header: String?, val indent: Boolean)

private fun flatten(choices: Array<ChoicePrompt.Choice>, indent: Boolean = false): List<ChoiceRow> =
    choices.flatMap { c ->
        val children = c.items
        when {
            c.separator -> emptyList()
            children != null -> listOf(ChoiceRow(null, c.label, false)) + flatten(children, indent = true)
            else -> listOf(ChoiceRow(c, null, indent))
        }
    }

@Composable
private fun ChoicePromptDialog(vm: BrowserViewModel, p: PendingPrompt.Choice) {
    val prompt = p.prompt
    val rows = remember(p) { flatten(prompt.choices) }
    val multiple = prompt.type == ChoicePrompt.Type.MULTIPLE
    val selected = remember(p) {
        mutableStateListOf<String>().apply { addAll(rows.mapNotNull { r -> r.choice?.takeIf { it.selected }?.id }) }
    }
    val colors = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = { vm.answer(p, prompt.dismiss()) },
        title = prompt.title?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(rows) { row ->
                    val choice = row.choice
                    if (choice == null) {
                        Text(
                            row.header.orEmpty(),
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                    } else {
                        val isOn = choice.id in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !choice.disabled, role = if (multiple) Role.Checkbox else Role.RadioButton) {
                                    if (multiple) {
                                        if (isOn) selected.remove(choice.id) else selected.add(choice.id)
                                    } else {
                                        vm.answer(p, prompt.confirm(choice))
                                    }
                                }
                                .padding(start = if (row.indent) 12.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (multiple) {
                                Checkbox(checked = isOn, onCheckedChange = null, enabled = !choice.disabled)
                            } else {
                                RadioButton(selected = choice.selected, onClick = null, enabled = !choice.disabled)
                            }
                            Text(
                                choice.label,
                                modifier = Modifier.padding(start = 12.dp),
                                color = if (choice.disabled) colors.onSurfaceVariant else colors.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (multiple) {
                TextButton(onClick = { vm.answer(p, prompt.confirm(selected.toTypedArray())) }) { Text("OK") }
            }
        },
        dismissButton = { TextButton(onClick = { vm.answer(p, prompt.dismiss()) }) { Text("Cancelar") } },
    )
}

private val palette = listOf(
    "#000000", "#5B6170", "#C9CDD6", "#FFFFFF",
    "#E5484D", "#F76B15", "#FFC53D", "#30A46C",
    "#12A594", "#0090FF", "#3B5BFD", "#8E4EC6",
    "#D6409F", "#7B93FF", "#12151C", "#E4E9FF",
)

@Composable
private fun ColorPromptDialog(vm: BrowserViewModel, p: PendingPrompt.Color) {
    val current = p.prompt.defaultValue?.uppercase(Locale.ROOT)
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.prompt.dismiss()) },
        title = { Text("Escolha uma cor") },
        text = {
            LazyVerticalGrid(columns = GridCells.Fixed(4), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(palette) { hex ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(hex)))
                                .border(
                                    width = if (hex == current) 3.dp else 1.dp,
                                    color = if (hex == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .clickable(role = Role.Button) { vm.answer(p, p.prompt.confirm(hex.lowercase(Locale.ROOT))) }
                                .semantics { contentDescription = "Cor $hex" }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { vm.answer(p, p.prompt.dismiss()) }) { Text("Cancelar") } },
    )
}

/** Datas e horas usam os seletores do próprio Android. */
@Composable
private fun DateTimePromptEffect(vm: BrowserViewModel, p: PendingPrompt.DateTime) {
    val context = LocalContext.current
    DisposableEffect(p) {
        val prompt = p.prompt
        val cal = parseDefault(prompt)
        var dialog: Dialog? = null
        var answered = false

        fun finish(value: String?) {
            if (answered) return
            answered = true
            vm.answer(p, if (value == null) prompt.dismiss() else prompt.confirm(value))
        }

        fun pickTime(onPicked: (Int, Int) -> Unit) {
            dialog = TimePickerDialog(
                context,
                { _, hour, minute -> onPicked(hour, minute) },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true,
            ).apply {
                setOnCancelListener { finish(null) }
                show()
            }
        }

        if (prompt.type == DateTimePrompt.Type.TIME) {
            pickTime { h, m -> finish(String.format(Locale.ROOT, "%02d:%02d", h, m)) }
        } else {
            dialog = DatePickerDialog(
                context,
                { _, year, month, day ->
                    when (prompt.type) {
                        DateTimePrompt.Type.MONTH ->
                            finish(String.format(Locale.ROOT, "%04d-%02d", year, month + 1))
                        DateTimePrompt.Type.WEEK -> {
                            val week = Calendar.getInstance().apply {
                                firstDayOfWeek = Calendar.MONDAY
                                minimalDaysInFirstWeek = 4
                                set(year, month, day)
                            }
                            finish(String.format(Locale.ROOT, "%04d-W%02d", week.weekYear, week.get(Calendar.WEEK_OF_YEAR)))
                        }
                        DateTimePrompt.Type.DATETIME_LOCAL -> pickTime { h, m ->
                            finish(String.format(Locale.ROOT, "%04d-%02d-%02dT%02d:%02d", year, month + 1, day, h, m))
                        }
                        else -> finish(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
                    }
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH),
            ).apply {
                setOnCancelListener { finish(null) }
                show()
            }
        }

        onDispose {
            dialog?.setOnCancelListener(null)
            dialog?.dismiss()
        }
    }
}

private fun parseDefault(prompt: DateTimePrompt): Calendar {
    val cal = Calendar.getInstance()
    val value = prompt.defaultValue ?: return cal
    runCatching {
        val date = Regex("""(\d{4})-(\d{2})(?:-(\d{2}))?""").find(value)
        if (date != null) {
            val (y, m, d) = date.destructured
            cal.set(Calendar.YEAR, y.toInt())
            cal.set(Calendar.MONTH, m.toInt() - 1)
            if (d.isNotEmpty()) cal.set(Calendar.DAY_OF_MONTH, d.toInt())
        }
        val time = Regex("""(\d{2}):(\d{2})""").find(value)
        if (time != null) {
            val (h, min) = time.destructured
            cal.set(Calendar.HOUR_OF_DAY, h.toInt())
            cal.set(Calendar.MINUTE, min.toInt())
        }
    }
    return cal
}

/** Envio de arquivos: abre o seletor de documentos do Android. */
@Composable
private fun FilePromptEffect(vm: BrowserViewModel, p: PendingPrompt.File) {
    val context = LocalContext.current
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        vm.answer(p, if (uri == null) p.prompt.dismiss() else p.prompt.confirm(context, uri))
    }
    val multiple = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.answer(p, if (uris.isEmpty()) p.prompt.dismiss() else p.prompt.confirm(context, uris.toTypedArray()))
    }
    LaunchedEffect(p) {
        val types = p.prompt.mimeTypes
            ?.filter { it.contains('/') }
            ?.takeIf { it.isNotEmpty() }
            ?.toTypedArray()
            ?: arrayOf("*/*")
        if (p.prompt.type == FilePrompt.Type.MULTIPLE) multiple.launch(types) else single.launch(types)
    }
}

@Composable
private fun AllowDenyDialog(
    title: String,
    message: String,
    allowLabel: String,
    denyLabel: String,
    onAnswer: (AllowOrDeny) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onAnswer(AllowOrDeny.DENY) },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = { onAnswer(AllowOrDeny.ALLOW) }) { Text(allowLabel) } },
        dismissButton = { TextButton(onClick = { onAnswer(AllowOrDeny.DENY) }) { Text(denyLabel) } },
    )
}

@Composable
private fun LoginSaveDialog(vm: BrowserViewModel, p: PendingPrompt.LoginSave) {
    val option = p.request.options.firstOrNull()
    if (option == null) {
        LaunchedEffect(p) { vm.answer(p, p.request.dismiss()) }
        return
    }
    val login = option.value
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.request.dismiss()) },
        title = { Text("Salvar a senha?") },
        text = {
            Text(
                buildString {
                    append("O Gara pode guardar a senha")
                    if (login.username.isNotBlank()) append(" de ${login.username}")
                    append(" para ${LoginStore.host(login.origin)}. Ela fica criptografada só neste aparelho.")
                }
            )
        },
        confirmButton = { TextButton(onClick = { vm.answer(p, p.request.confirm(option)) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = { vm.answer(p, p.request.dismiss()) }) { Text("Agora não") } },
    )
}

@Composable
private fun LoginSelectDialog(vm: BrowserViewModel, p: PendingPrompt.LoginSelect) {
    val options = p.request.options
    AlertDialog(
        onDismissRequest = { vm.answer(p, p.request.dismiss()) },
        title = { Text("Entrar com qual conta?") },
        text = {
            Column {
                options.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider()
                    Text(
                        option.value.username.ifBlank { "(sem usuário)" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { vm.answer(p, p.request.confirm(option)) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { vm.answer(p, p.request.dismiss()) }) { Text("Cancelar") } },
    )
}
