package com.shilapi.xcertplay.airplay

/**
 * The light or dark mode DiPlay applies to CarPlay now. `/info` declares it, so the iPhone starts in the
 * right mode. One controller serves several connections, so [AirPlayConfig] would keep an old value.
 */
object CarPlayAppearance {
    @Volatile
    var night: Boolean = false
}
