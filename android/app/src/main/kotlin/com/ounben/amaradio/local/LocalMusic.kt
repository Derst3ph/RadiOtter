package com.ounben.amaradio.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.core.content.ContextCompat
import com.ounben.amaradio.station.DataRadioStation
import java.util.concurrent.ConcurrentHashMap

/**
 * Audio files stored on the phone, represented as stations so that the existing
 * player, skip buttons and Android Auto browser can handle them.
 */
object LocalMusic {
    private const val TAG = "LocalMusic"
    private const val ID_PREFIX = "local_"

    private val artists = ConcurrentHashMap<String, String>()

    @Volatile
    private var tracks: List<DataRadioStation> = emptyList()

    val permission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isLocalId(id: String?): Boolean = id?.startsWith(ID_PREFIX) == true

    fun isLocal(station: DataRadioStation?): Boolean = isLocalId(station?.StationUuid)

    fun artist(id: String): String = artists[id].orEmpty()

    /** Queries the media library. Blocking: do not call on the main thread. */
    fun load(context: Context): List<DataRadioStation> {
        if (!hasPermission(context)) return emptyList()
        val result = ArrayList<DataRadioStation>()
        try {
            val columns = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST
            )
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                columns,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.ARTIST}, ${MediaStore.Audio.Media.ALBUM}, " +
                    "${MediaStore.Audio.Media.TRACK}, ${MediaStore.Audio.Media.TITLE}"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(0)
                    val id = "$ID_PREFIX$rowId"
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, rowId)
                    artists[id] = cursor.getString(2)?.takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty()
                    result.add(
                        DataRadioStation(
                            Name = cursor.getString(1).orEmpty(),
                            StationUuid = id,
                            StreamUrl = uri.toString()
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read local music", t)
        }
        tracks = result
        return result
    }

    /** The list of the last query, queried now if there was none yet. */
    fun cached(context: Context): List<DataRadioStation> = tracks.ifEmpty { load(context) }

    private fun uriFor(id: String): Uri? {
        val rowId = id.removePrefix(ID_PREFIX).toLongOrNull() ?: return null
        return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, rowId)
    }

    /** Cover art of a track, or null if it has none. Blocking. */
    fun artwork(context: Context, id: String, size: Int): Bitmap? {
        val uri = uriFor(id) ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(size, size), null)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                } finally {
                    retriever.release()
                }
            }
        } catch (_: Exception) {
            null // No cover art is normal for local files.
        }
    }
}
