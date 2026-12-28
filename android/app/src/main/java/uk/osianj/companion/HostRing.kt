package uk.osianj.companion

/**
 * The PC's addresses (home, then away) and which one to try next. Starts with the one that worked last, so
 * opening the app doesn't wait on an address that can't answer from here.
 */
class HostRing {
    private var hosts: List<String> = emptyList()
    private var index = 0
    private var failures = 0

    val current: String get() = hosts.getOrElse(index) { "" }

    /** New settings, or the same ones again: keeps the current address if it's still in the list. */
    fun set(addresses: List<String>) {
        val keep = current
        hosts = addresses.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        index = hosts.indexOf(keep).coerceAtLeast(0)
        failures = 0
    }

    fun worked() { failures = 0 }

    /** The current address failed: move to the next. True once every address has failed in a row. */
    fun failed(): Boolean {
        if (hosts.isEmpty()) return true
        index = (index + 1) % hosts.size
        failures++
        if (failures < hosts.size) return false
        failures = 0
        return true
    }
}
