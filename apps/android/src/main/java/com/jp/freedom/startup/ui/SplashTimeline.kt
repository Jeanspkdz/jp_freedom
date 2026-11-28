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

internal fun splashEaseOut(value: Float): Float {
    val remaining = 1f - value.coerceIn(0f, 1f)
    return 1f - remaining * remaining * remaining
}

/** Reference-space geometry; the orbit and its satellite use the same inclined ellipse. */
internal object SplashVisualConfiguration {
    const val FinalHoldMillis = 1000
    const val ReferenceSeconds = 4.5f
    const val BackgroundStars = 350
    const val ConvergenceParticles = 480
    const val CachedGalaxyParticles = 26000
    const val TextureEdge = 760
    const val EmblemCenterY = .375f
    const val WordmarkTop = .483f
    const val EmblemSize = 142f
    const val OrbitRadiusX = 63f
    const val OrbitRadiusY = 21f
    const val OrbitRotation = -39f
}

internal data class SplashPoint(val x: Float, val y: Float)

internal fun splashSatellitePosition(seconds: Float): SplashPoint {
    val progress = splashEaseOut(splashPhase(seconds, 1.3f, 1.9f))
    val angle = kotlin.math.PI.toFloat() + progress * (kotlin.math.PI.toFloat() + .12f)
    val rotation = SplashVisualConfiguration.OrbitRotation * kotlin.math.PI.toFloat() / 180f
    val x = SplashVisualConfiguration.OrbitRadiusX * kotlin.math.cos(angle)
    val y = SplashVisualConfiguration.OrbitRadiusY * kotlin.math.sin(angle)
    return SplashPoint(
        71f + x * kotlin.math.cos(rotation) - y * kotlin.math.sin(rotation),
        71f + x * kotlin.math.sin(rotation) + y * kotlin.math.cos(rotation),
    )
}
