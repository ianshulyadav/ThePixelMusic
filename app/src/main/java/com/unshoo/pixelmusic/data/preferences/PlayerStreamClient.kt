package com.unshoo.pixelmusic.data.preferences

/** One saved route drives both the module switch and the playback client selector. */
enum class PlayerStreamClient {
    ANDROID_VR,
    WEB_REMIX,
    INNERTUBE_X,
    INNERTUBE_X_AUTO;

    val usesInnerTubeX: Boolean get() = this == INNERTUBE_X || this == INNERTUBE_X_AUTO
    val prefersVision: Boolean get() = this == INNERTUBE_X

    internal fun withModuleEnabled(enabled: Boolean, previousLegacy: String?): PlayerStreamClient = when {
        enabled == usesInnerTubeX -> this
        enabled -> INNERTUBE_X
        previousLegacy == WEB_REMIX.name -> WEB_REMIX
        else -> ANDROID_VR
    }

    companion object {
        fun fromStored(value: String?): PlayerStreamClient = when (value) {
            // The previous selector saved the Vision route under its own name.
            "VISIONOS" -> INNERTUBE_X
            else -> entries.firstOrNull { it.name == value } ?: INNERTUBE_X
        }
    }
}
