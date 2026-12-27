package com.chad.pianokit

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
