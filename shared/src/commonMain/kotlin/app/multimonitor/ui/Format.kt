package app.multimonitor.ui

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

fun bytes(b: Number): String {
    var v = b.toDouble(); val u = arrayOf("B", "KB", "MB", "GB", "TB"); var i = 0
    while (abs(v) >= 1024 && i < u.lastIndex) { v /= 1024; i++ }
    return "${fmt(v, if (i == 0) 0 else 1)} ${u[i]}"
}

fun rate(bps: Double) = bytes(bps) + "/s"

fun fmt(v: Double, digits: Int): String {
    val m = 10.0.pow(digits)
    val r = (v * m).roundToInt() / m
    return if (digits == 0) r.toInt().toString() else r.toString()
}

fun uptime(sec: Double): String {
    val s = sec.toLong(); val d = s / 86400; val h = s % 86400 / 3600; val m = s % 3600 / 60
    return if (d > 0) "${d}d ${h}h" else if (h > 0) "${h}h ${m}m" else "${m}m"
}
