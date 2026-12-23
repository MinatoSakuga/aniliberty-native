@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package top.anilibris.app.player

import androidx.media3.effect.ConvolutionFunction1D
import androidx.media3.effect.SeparableConvolution
import kotlin.math.abs

/**
 * Повышение чёткости без изменения разрешения и трафика: ядро 1×3 с центром (1 + 2a) и соседями (−a).
 * Сумма весов равна 1, поэтому средняя яркость не меняется. [amount] — сила эффекта (0.2 мягко, 0.35 заметно).
 */
class SharpenEffect(private val amount: Float = 0.25f) : SeparableConvolution() {
    override fun getConvolution(presentationTimeUs: Long): ConvolutionFunction1D = SharpenFunction(amount)
}

private class SharpenFunction(private val a: Float) : ConvolutionFunction1D {
    override fun domainStart(): Float = -1.5f
    override fun domainEnd(): Float = 1.5f
    override fun value(samplePosition: Float): Float {
        val x = abs(samplePosition)
        return when {
            x <= 0.5f -> 1f + 2f * a
            abs(x - 1f) <= 0.5f -> -a
            else -> 0f
        }
    }
}
