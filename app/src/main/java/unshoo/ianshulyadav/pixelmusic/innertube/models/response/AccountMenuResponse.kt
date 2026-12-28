/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.models.response

import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo
import unshoo.ianshulyadav.pixelmusic.innertube.models.Thumbnails
import kotlinx.serialization.Serializable

@Serializable
data class AccountMenuResponse(
    val actions: List<Action> = emptyList(),
) {
    fun activeAccount(): AccountInfo? = actions.firstNotNullOfOrNull {
        it.openPopupAction?.popup?.multiPageMenuRenderer?.header?.activeAccountHeaderRenderer?.toAccountInfo()
    }

    @Serializable
    data class Label(val simpleText: String? = null, val runs: List<Part>? = null) {
        @Serializable
        data class Part(val text: String = "")

        fun value(): String? = (simpleText?.takeIf { it.isNotBlank() }
            ?: runs.orEmpty().joinToString("") { it.text }).trim().ifBlank { null }
    }

    @Serializable
    data class Action(
        val openPopupAction: OpenPopupAction? = null,
    ) {
        @Serializable
        data class OpenPopupAction(
            val popup: Popup? = null,
        ) {
            @Serializable
            data class Popup(
                val multiPageMenuRenderer: MultiPageMenuRenderer? = null,
            ) {
                @Serializable
                data class MultiPageMenuRenderer(
                    val header: Header? = null,
                ) {
                    @Serializable
                    data class Header(
                        val activeAccountHeaderRenderer: ActiveAccountHeaderRenderer? = null,
                    ) {
                        @Serializable
                        data class ActiveAccountHeaderRenderer(
                            val accountName: Label? = null,
                            val email: Label? = null,
                            val channelHandle: Label? = null,
                            val accountPhoto: Thumbnails? = null,
                        ) {
                            fun toAccountInfo(): AccountInfo? {
                                val handle = channelHandle?.value()
                                val name = accountName?.value() ?: handle ?: return null
                                return AccountInfo(
                                    name = name,
                                    email = email?.value(),
                                    channelHandle = handle,
                                    thumbnailUrl = accountPhoto?.thumbnails?.lastOrNull {
                                        it.normalizedUrl.startsWith("https://")
                                    }?.normalizedUrl,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
