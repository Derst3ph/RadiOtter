package com.ounben.amaradio.utils

import android.content.ContentProvider
import android.content.Context
import android.content.ContentValues
import android.database.Cursor
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.net.toUri
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ounben.amaradio.local.LocalMusic
import com.ounben.amaradio.logo.LogoFinder
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream

class StationIconProvider : ContentProvider() {

    companion object {
        private const val TAG = "IconProvider"
        private const val ICON_SIZE = 320
        private const val LOAD_TIMEOUT_MS = 4000L

        @Volatile
        private var authority = "com.ounben.amaradio.stationicons"

        fun getIconUri(uuid: String, name: String, remoteUrl: String? = null, forCar: Boolean = false): Uri {
            val builder = Uri.Builder()
                .scheme("content")
                .authority(authority)
                .appendPath(uuid)
                .appendQueryParameter("name", name)
            if (forCar) builder.appendQueryParameter("car", "1")

            if (!remoteUrl.isNullOrBlank() && remoteUrl != "null") {
                builder.appendQueryParameter("url", remoteUrl)
                // Pass through timestamp if present to invalidate external caches (Android Auto)
                try {
                    val uri = remoteUrl.toUri()
                    if (uri.isHierarchical) {
                        uri.getQueryParameter("t")?.let { builder.appendQueryParameter("t", it) }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to inspect remoteUrl query parameters for uuid=$uuid", t)
                }
            }

            return builder.build()
        }
    }

    override fun onCreate(): Boolean = true

    override fun attachInfo(context: Context, info: ProviderInfo) {
        // Own builds use another application id and therefore another authority.
        authority = info.authority
        super.attachInfo(context, info)
    }

    private fun storeIcon(ctx: Context, source: Any, target: File): Boolean {
        return try {
            val request = ImageRequest.Builder(ctx)
                .data(source)
                .size(ICON_SIZE)
                .allowHardware(false)
                .build()
            val result = runBlocking {
                withTimeoutOrNull(LOAD_TIMEOUT_MS) { ctx.imageLoader.execute(request) }
            }
            val drawable = (result as? SuccessResult)?.drawable ?: return false
            val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: ICON_SIZE
            val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: ICON_SIZE
            val scale = ICON_SIZE.toFloat() / maxOf(width, height)
            val w = (width * scale).toInt().coerceAtLeast(1)
            val h = (height * scale).toInt().coerceAtLeast(1)

            // Square white canvas: transparent logos stay visible on dark car displays.
            val square = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(square)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(
                drawable.toBitmap(w, h, Bitmap.Config.ARGB_8888),
                (ICON_SIZE - w) / 2f,
                (ICON_SIZE - h) / 2f,
                null
            )

            target.parentFile?.mkdirs()
            val temp = File.createTempFile("icon", ".tmp", target.parentFile)
            FileOutputStream(temp).use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            temp.renameTo(target) || target.isFile
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load station icon into ${target.name}", t)
            false
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val plain = openLogo(uri) ?: return null
        if (!uri.isHierarchical || uri.getQueryParameter("car") == null) return plain
        return try {
            val ctx = context ?: return plain
            val logo = ParcelFileDescriptor.AutoCloseInputStream(openLogo(uri) ?: return plain)
                .use { BitmapFactory.decodeStream(it) } ?: return plain
            val dir = File(ctx.cacheDir, "car_artwork").apply { mkdirs() }
            // openLogo() has validated the segment as a plain file name.
            val target = File(dir, "${uri.lastPathSegment}.jpg")
            val temp = File.createTempFile("car", ".tmp", dir)
            FileOutputStream(temp).use {
                CarArtwork.style(logo, waves = false).compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            if (!temp.renameTo(target)) temp.delete()
            val styled = ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
            plain.close()
            styled
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to style car artwork", t)
            plain
        }
    }

    private fun openLogo(uri: Uri): ParcelFileDescriptor? {
        return try {
            val rawSegment = uri.lastPathSegment
            if (rawSegment.isNullOrBlank() || rawSegment == "." || rawSegment == ".." || rawSegment.contains('/') || rawSegment.contains('\\')) {
                Log.w(TAG, "Rejected invalid station icon segment: $rawSegment")
                return null
            }
            val stationUuid = rawSegment
            val name = try {
                if (uri.isHierarchical) uri.getQueryParameter("name") ?: "Radio" else "Radio"
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to parse 'name' query parameter", t)
                "Radio"
            }
            val remoteUrl = try {
                if (uri.isHierarchical) uri.getQueryParameter("url") else null
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to parse 'url' query parameter", t)
                null
            }

            val ctx = context ?: return null

            // 1. Suche im permanenten Ordner station_icons
            val iconDir = File(ctx.filesDir, "station_icons")
            val iconFile = File(iconDir, "$stationUuid.jpg")
            val dirCanonical = iconDir.canonicalPath
            val fileCanonical = iconFile.canonicalPath
            if (!fileCanonical.startsWith("$dirCanonical${File.separator}")) {
                Log.w(TAG, "Rejected path traversal attempt for segment: $stationUuid")
                return null
            }

            if (iconFile.isFile && iconFile.length() > 0) {
                try {
                    return ParcelFileDescriptor.open(iconFile, ParcelFileDescriptor.MODE_READ_ONLY)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to open cached station icon for $stationUuid", t)
                }
            }

            // 2. Load the logo (Coil disk cache or network) and always hand out a real, small JPEG.
            // Android Auto cannot decode every raw favicon format, and lists that were never
            // opened on the phone have no cached logo yet. Decoding also guarantees that this
            // exported provider never returns the content of a non-image file.
            val source: Any? = when {
                LocalMusic.isLocalId(stationUuid) -> LocalMusic.artwork(ctx, stationUuid, ICON_SIZE)
                remoteUrl == null -> null
                remoteUrl.startsWith("file:/") -> remoteUrl.toUri().path?.let { File(it) }
                remoteUrl.startsWith("http://") || remoteUrl.startsWith("https://") -> remoteUrl
                else -> null
            }
            if (source != null && storeIcon(ctx, source, iconFile)) {
                return ParcelFileDescriptor.open(iconFile, ParcelFileDescriptor.MODE_READ_ONLY)
            }

            // 2b. No own logo (or a dead link): borrow the one of the same broadcaster.
            if (!LocalMusic.isLocalId(stationUuid)) {
                val sibling = LogoFinder.find(ctx, stationUuid, name)
                if (sibling != null && sibling != remoteUrl && storeIcon(ctx, sibling, iconFile)) {
                    return ParcelFileDescriptor.open(iconFile, ParcelFileDescriptor.MODE_READ_ONLY)
                }
                val website = LogoFinder.fromWebsite(ctx, stationUuid, name)
                if (website != null && storeIcon(ctx, website, iconFile)) {
                    return ParcelFileDescriptor.open(iconFile, ParcelFileDescriptor.MODE_READ_ONLY)
                }
            }

            // 3. Letzter Ausweg: Platzhalter als RAM-Stream (KEINE Datei schreiben!)
            // So verhindern wir, dass wir den Pfad für spätere echte Bilder mit einem Platzhalter-File blockieren.
            openPipeHelper(uri, "image/jpeg", null, null) { output, _, _, _, _ ->
                var bitmap: Bitmap? = null
                try {
                    bitmap = StationPlaceholderUtils.createPlaceholderBitmap(name, stationUuid, size = 256)
                    FileOutputStream(output.fileDescriptor).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Pipe transfer failed for $stationUuid", t)
                } finally {
                    try {
                        bitmap?.recycle()
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed to recycle placeholder bitmap for $stationUuid", t)
                    }
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "openFile failed for uri=$uri", t)
            null
        }
    }

    override fun query(uri: Uri, p1: Array<out String>?, p2: String?, p3: Array<out String>?, p4: String?): Cursor? = null
    override fun getType(uri: Uri): String = "image/jpeg"
    override fun insert(uri: Uri, p1: ContentValues?): Uri? = null
    override fun delete(uri: Uri, p1: String?, p2: Array<out String>?): Int = 0
    override fun update(uri: Uri, p1: ContentValues?, p2: String?, p3: Array<out String>?): Int = 0
}
