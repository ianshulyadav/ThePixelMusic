package com.unshoo.pixelmusic.ui.glancewidget

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.unshoo.pixelmusic.data.model.PlayerInfo
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

internal val Context.widgetState by dataStore(
    fileName = "pixelPlayPlayerInfo_v1_json",
    serializer = PlayerInfoJsonSerializer(Json { ignoreUnknownKeys = true }),
    corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { PlayerInfo() },
)

private class PlayerInfoJsonSerializer(private val json: Json) : Serializer<PlayerInfo> {
    override val defaultValue: PlayerInfo = PlayerInfo() // Default instance of the data class

    override suspend fun readFrom(input: InputStream): PlayerInfo {
        try {
            val string = input.bufferedReader().use { it.readText() }
            if (string.isBlank()) return defaultValue // Handle empty file case
            return json.decodeFromString<PlayerInfo>(string)
        } catch (exception: SerializationException) {
            throw CorruptionException("Cannot read json.", exception)
        } catch (e: IOException) {
            throw CorruptionException("Cannot read json due to IO issue.", e)
        }
    }

    override suspend fun writeTo(t: PlayerInfo, output: OutputStream) {
        output.bufferedWriter().use {
            it.write(json.encodeToString(t))
        }
    }
}