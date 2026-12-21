package br.com.kobbo.gara.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.kobbo.gara.R
import br.com.kobbo.gara.browser.ReadAloud

/** Controles da leitura em voz alta, flutuando acima da barra de baixo. */
@Composable
fun ReadAloudBar(readAloud: ReadAloud, modifier: Modifier = Modifier) {
    if (readAloud.state == ReadAloud.State.IDLE) return
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    readAloud.title.ifBlank { "Ouvindo a página" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.onSurface,
                )
                Text(
                    when (readAloud.state) {
                        ReadAloud.State.LOADING -> "Preparando a leitura…"
                        ReadAloud.State.PAUSED -> "Pausado · trecho ${readAloud.index + 1} de ${readAloud.total}"
                        else -> "Trecho ${readAloud.index + 1} de ${readAloud.total}"
                    },
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            IconButton(onClick = readAloud::previous, modifier = Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_back), "Trecho anterior", Modifier.size(20.dp))
            }
            if (readAloud.state == ReadAloud.State.LOADING) {
                CircularProgressIndicator(Modifier.padding(10.dp).size(24.dp), strokeWidth = 2.dp)
            } else {
                val speaking = readAloud.state == ReadAloud.State.SPEAKING
                FilledIconButton(
                    onClick = { if (speaking) readAloud.pause() else readAloud.resume() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        painterResource(if (speaking) R.drawable.ic_pause else R.drawable.ic_play),
                        if (speaking) "Pausar" else "Continuar",
                        Modifier.size(20.dp),
                    )
                }
            }
            IconButton(onClick = readAloud::next, modifier = Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_forward), "Próximo trecho", Modifier.size(20.dp))
            }
            IconButton(onClick = readAloud::stop, modifier = Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_close), "Parar a leitura", Modifier.size(18.dp))
            }
        }
    }
}
