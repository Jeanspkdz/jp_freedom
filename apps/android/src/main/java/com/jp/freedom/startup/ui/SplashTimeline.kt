package com.jp.freedom.startup.ui

/** All authored timings use the same 4.5-second reference clock. */
internal data class SplashTimeline(val durationMillis:Int=2300) {
    init {require(durationMillis>0)}
    companion object {val Production=SplashTimeline();val Cinematic=SplashTimeline(4500)}
}

internal fun splashSmooth(value:Float):Float {
    val p=value.coerceIn(0f,1f)
    return p*p*(3f-2f*p)
}

internal fun splashPhase(seconds:Float,start:Float,duration:Float)=((seconds-start)/duration).coerceIn(0f,1f)
