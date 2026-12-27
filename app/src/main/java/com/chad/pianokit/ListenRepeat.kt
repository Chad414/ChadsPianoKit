package com.chad.pianokit

import kotlin.random.Random

internal enum class ListenRepeat(val label: String) {
    Off("Repeat off"), All("Repeat playlist"), One("Repeat one");

    fun forSong(userMidi: Boolean) = if (this == All && !userMidi) Off else this

    fun next(userMidi: Boolean) = when (forSong(userMidi)) {
        Off -> if (userMidi) All else One
        All -> One
        One -> Off
    }
}

internal fun <T> repeatOrder(playlist: List<T>, current: T): List<T> {
    val index = playlist.indexOf(current)
    if (index < 0) return emptyList()
    return playlist.drop(index + 1) + playlist.take(index + 1)
}

internal fun <T> shuffleOrder(
    playlist: List<T>,
    current: T,
    remaining: List<T>?,
    repeatPlaylist: Boolean,
    random: Random = Random.Default,
): List<T> {
    if (remaining == null) {
        val firstCycle = playlist.filterNot { it == current }.shuffled(random)
        if (firstCycle.isNotEmpty() || !repeatPlaylist) return firstCycle
    } else if (remaining.isNotEmpty() || !repeatPlaylist) {
        return remaining
    }

    return playlist.shuffled(random).toMutableList().apply {
        if (size > 1 && first() == current) {
            val next = random.nextInt(1, size)
            this[0] = this[next]
            this[next] = current
        }
    }
}
