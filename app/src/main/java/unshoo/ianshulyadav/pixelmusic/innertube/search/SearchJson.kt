/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * JSON helpers shared by the search parsers.
 *
 * They are deliberately total: every accessor returns `null` (or an empty list) instead of
 * throwing, so one unexpected key only costs one row instead of the whole page.
 */

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

internal fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

internal fun JsonArray?.items(): List<JsonElement> = this?.toList() ?: emptyList()

internal fun JsonElement?.objects(): List<JsonObject> =
    this.asArray().items().mapNotNull { it as? JsonObject }

internal fun JsonObject.singleObject(key: String): JsonObject? = this[key].asObject()

internal fun JsonObject.string(key: String): String? = this[key].stringOrNull()

internal fun JsonElement?.stringOrNull(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/** Text of a `{ "runs": [...] }` / `{ "simpleText": "..." }` / plain-string node. */
internal fun JsonElement?.runsText(): String? {
    val obj = this.asObject() ?: return this.stringOrNull()
    obj.stringOrNull()?.let { return it }
    obj["simpleText"].stringOrNull()?.let { return it }
    return obj["runs"].objects()
        .joinToString(separator = "") { it.string("text").orEmpty() }
        .takeIf { it.isNotBlank() }
}
