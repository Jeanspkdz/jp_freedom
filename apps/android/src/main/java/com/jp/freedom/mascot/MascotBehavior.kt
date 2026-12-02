package com.jp.freedom.mascot

/** Persistent poses and brief reactions are separate: a greeting never ends focus or rest. */
enum class MascotMood(val description: String) {
    CURIOUS("curious"), HAPPY("happy"), THINKING("thinking"), FOCUSED("focused"),
    RESTING("resting"), SLEEPING("sleeping"), SURPRISED("surprised"),
}

enum class MascotReaction(val seconds: Float) {
    WAVE(1.4f), LAUNCH(1.2f), CELEBRATE(2.2f), ACKNOWLEDGE(1.1f), WAKE(1.5f),
}

/** A bounded, saveable event history. Stable domain IDs prevent navigation/recreation replays. */
internal class MascotEventHistory(previous: Collection<String> = emptyList()) {
    private val events = previous.toList().takeLast(128).toMutableList()
    fun claim(key: String): Boolean {
        if (key in events) return false
        events.add(key)
        if (events.size > 128) events.removeAt(0)
        return true
    }
    fun snapshot(): List<String> = events.toList()
}
