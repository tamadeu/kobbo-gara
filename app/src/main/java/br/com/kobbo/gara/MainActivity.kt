package br.com.kobbo.gara

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.ui.BrowserScreen
import br.com.kobbo.gara.ui.theme.GaraTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            GaraTheme {
                BrowserScreen(viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.saveTabsNow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val url = intent.dataString ?: return
        viewModel.openFromIntent(url)
    }
}
