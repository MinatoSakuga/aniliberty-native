package top.anilibris.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.anilibris.app.data.Episode
import top.anilibris.app.data.Release
import top.anilibris.app.ui.PosterArt

/** Карточка «Следующая серия» в конце текущей. [countdown] идёт от 0 до 1; по его завершении включается следующая серия. */
@Composable
fun NextEpisodeCard(release: Release?, next: Episode, countdown: Animatable<Float, AnimationVector1D>, finished: Boolean, onPlayNow: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val secondsLeft = kotlin.math.ceil(10f * (1f - countdown.value)).toInt().coerceIn(0, 10)
    Surface(
        modifier = modifier.width(280.dp).clickable(onClick = onPlayNow),
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = .78f),
        contentColor = Color.White
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (release != null) PosterArt(release, Modifier.size(54.dp, 74.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(release?.name?.main ?: "AniLibris", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Серия ${next.number}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
                    Text(if (finished) "Начнётся через $secondsLeft с" else "Начнётся после титров", color = Color.White.copy(alpha = .7f), fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                }
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Не показывать", tint = Color.White) }
            }
            LinearProgressIndicator(
                progress = { countdown.value },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = .2f)
            )
        }
    }
}
