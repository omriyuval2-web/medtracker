package com.yuval.medtracker.data

/** Version names like "3.24" or "v3.15.1", compared part by part. Pure logic so it can be unit tested. */
object Versions {
    private fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V").split('.', '-', ' ').map { p -> p.takeWhile { it.isDigit() } }
            .takeWhile { it.isNotEmpty() }.map { it.toInt() }

    /** True if [remote] is a later version than [local]. Unreadable versions are never newer. */
    fun isNewer(remote: String, local: String): Boolean {
        val r = parts(remote)
        val l = parts(local)
        if (r.isEmpty()) return false
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** The release's tag without its leading "v". */
    fun clean(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")
}
