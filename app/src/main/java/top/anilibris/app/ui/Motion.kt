package top.anilibris.app.ui

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** Глобальный флаг «Меньше движения»: выставляется из настроек, читается всеми анимациями интерфейса. */
object Motion {
    @Volatile var reduced: Boolean = false
}

/** tween, который учитывает «Меньше движения»: при включённом флаге переход мгновенный. */
fun <T> mtween(durationMillis: Int = 300, delayMillis: Int = 0, easing: Easing = FastOutSlowInEasing): FiniteAnimationSpec<T> =
    if (Motion.reduced) snap(0) else tween(durationMillis, delayMillis, easing)

/** spring с тем же учётом «Меньше движения». */
fun <T> mspring(dampingRatio: Float = Spring.DampingRatioNoBouncy, stiffness: Float = Spring.StiffnessMedium): FiniteAnimationSpec<T> =
    if (Motion.reduced) snap(0) else spring(dampingRatio = dampingRatio, stiffness = stiffness)
