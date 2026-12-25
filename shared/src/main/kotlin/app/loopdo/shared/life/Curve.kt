package app.loopdo.shared.life

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/**
 * Slopes for a smooth line through every point that never swings past them (Fritsch and Carlson): a graph must not
 * show a peak nobody logged. [x] must rise.
 */
fun monotoneSlopes(x: FloatArray, y: FloatArray): FloatArray {
    val n = x.size
    if (n < 2) return FloatArray(n)
    val d = FloatArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
    return FloatArray(n) { i ->
        when {
            i == 0 -> d[0]
            i == n - 1 -> d[n - 2]
            d[i - 1] * d[i] <= 0f -> 0f
            else -> sign(d[i]) * min(abs(d[i - 1] + d[i]) / 2, 3 * min(abs(d[i - 1]), abs(d[i])))
        }
    }.also { m -> // the ends obey the same bound
        if (abs(m[0]) > 3 * abs(d[0])) m[0] = 3 * d[0]
        if (abs(m[n - 1]) > 3 * abs(d[n - 2])) m[n - 1] = 3 * d[n - 2]
    }
}
