package br.com.kobbo.gara.browser

import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AlertPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AuthPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AutocompleteRequest
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ButtonPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ColorPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import org.mozilla.geckoview.GeckoSession.PromptDelegate.RepostConfirmPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.TextPrompt

/** Um pedido da página esperando resposta da pessoa (alerta, select, arquivo, senha…). */
sealed class PendingPrompt(val result: GeckoResult<PromptResponse>) {
    class Alert(val prompt: AlertPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Button(val prompt: ButtonPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Text(val prompt: TextPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Auth(val prompt: AuthPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Choice(val prompt: ChoicePrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Color(val prompt: ColorPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class DateTime(val prompt: DateTimePrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class File(val prompt: FilePrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class Repost(val prompt: RepostConfirmPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class BeforeUnload(val prompt: BeforeUnloadPrompt, r: GeckoResult<PromptResponse>) : PendingPrompt(r)
    class LoginSave(
        val request: AutocompleteRequest<Autocomplete.LoginSaveOption>,
        r: GeckoResult<PromptResponse>,
    ) : PendingPrompt(r)
    class LoginSelect(
        val request: AutocompleteRequest<Autocomplete.LoginSelectOption>,
        r: GeckoResult<PromptResponse>,
    ) : PendingPrompt(r)
}

/** Telas que cobrem o navegador. */
enum class Panel { TABS, HISTORY, BOOKMARKS, DOWNLOADS, LOGINS, SETTINGS, SITE_PERMISSIONS }
