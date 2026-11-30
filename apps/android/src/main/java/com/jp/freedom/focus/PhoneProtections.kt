package com.jp.freedom.focus

data class PhoneProtections(
    val appBlocking: Boolean,
    val websiteProtection: Boolean,
    val timerReliability: Boolean,
    val notifications: Boolean,
) {
    val missing: List<String>
        get() = buildList {
            if (!appBlocking) add("App blocking")
            if (!websiteProtection) add("Website protection")
            if (!timerReliability) add("Timer reliability")
            if (!notifications) add("Notifications")
        }

    val ready: Boolean get() = missing.isEmpty()
}
