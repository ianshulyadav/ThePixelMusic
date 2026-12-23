package com.unshoo.pixelmusic.data.preferences

/** One saved route drives both the module switch and the playback client selector. */
enum class PlayerStreamClient {
    ANDROID_VR,
    WEB_REMIX,
    INNERTUBE_X_AUTO;

    val usesInnerTubeX: Boolean get() = this == INNERTUBE_X_AUTO

    internal fun withModuleEnabled(enabled: Boolean, previousLegacy: String?): PlayerStreamClient = when {
        enabled == usesInnerTubeX -> this
        enabled -> INNERTUBE_X_AUTO
        previousLegacy == WEB_REMIX.name -> WEB_REMIX
        else -> ANDROID_VR
    }

    companion object {
        fun fromStored(value: String?): PlayerStreamClient = when (value) {
            // Migrate removed Vision-first routes cleanly to InnerTubeX Auto.
            "INNERTUBE_X", "VISIONOS" -> INNERTUBE_X_AUTO
            else -> entries.firstOrNull { it.name == value } ?: INNERTUBE_X_AUTO
        }
    }
}
