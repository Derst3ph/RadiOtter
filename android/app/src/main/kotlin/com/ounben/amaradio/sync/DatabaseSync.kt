package com.ounben.amaradio.sync

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteFullException
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.preference.PreferenceManager
import androidx.room.withTransaction
import com.ounben.amaradio.AMARadioApp
import com.ounben.amaradio.database.AMARadioDatabase
import com.ounben.amaradio.database.toEntity
import com.ounben.amaradio.station.DataRadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream

sealed class DatabaseSyncState {
    object Idle : DatabaseSyncState()
    data class Running(
        val current: Int,
        val total: Int,
        val formattedProgress: String,
        val mode: String
    ) : DatabaseSyncState()
    data class Success(val message: String, val lastSyncTime: String) : DatabaseSyncState()
    data class Error(val message: String) : DatabaseSyncState()
}

class DatabaseSync(context: Context) {

    private val appContext = context.applicationContext ?: context
    private val app = appContext as? AMARadioApp
    private val loader = DatabaseLoader(appContext)
    private val database by lazy { AMARadioDatabase.getDatabase(appContext) }
    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(appContext) }

    private val numberFormat = DecimalFormat("#,###")

    companion object {
        private const val TAG = "DatabaseSync"
        private val syncMutex = Mutex()
        private val _progressFlow = MutableStateFlow<DatabaseSyncState>(DatabaseSyncState.Idle)
        val progressFlow: StateFlow<DatabaseSyncState> = _progressFlow.asStateFlow()
    }

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to inspect network capabilities", t)
            false
        }
    }

    suspend fun syncDatabase(
        mode: String = "full",
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit = { _, _, _ -> }
    ): Boolean = withContext(Dispatchers.IO) {
        if (syncMutex.isLocked) {
            Log.w(TAG, "A database sync is already in progress. Skipping duplicate execution.")
            return@withContext true
        }

        syncMutex.withLock {
            if (!isNetworkAvailable()) {
                val errorMsg = getStringSafe(com.ounben.amaradio.R.string.database_error_no_connection, "No internet connection")
                Log.w(TAG, "Skipping sync (mode=$mode): no internet connection")
                _progressFlow.value = DatabaseSyncState.Error(errorMsg)
                return@withLock false
            }

            try {
                when (mode) {
                    "background" -> performBackgroundSync(onProgress)
                    "incremental" -> performIncrementalSync(onProgress)
                    else -> performFullSync(onProgress)
                }
            } catch (e: CancellationException) {
                Log.i(TAG, "Database sync cancelled (mode=$mode)")
                _progressFlow.value = DatabaseSyncState.Idle
                throw e
            } catch (e: SQLiteFullException) {
                Log.e(TAG, "Disk full during sync (mode=$mode)", e)
                val errorMsg = getStringSafe(com.ounben.amaradio.R.string.database_error_no_space, "Not enough storage space")
                _progressFlow.value = DatabaseSyncState.Error(errorMsg)
                false
            } catch (t: Throwable) {
                Log.e(TAG, "Sync failed (mode=$mode): ${t.message}", t)
                val errorMsg = t.localizedMessage ?: getStringSafe(com.ounben.amaradio.R.string.database_error_failed, "Database sync failed")
                _progressFlow.value = DatabaseSyncState.Error(errorMsg)
                false
            }
        }
    }

    private suspend fun performBackgroundSync(
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit
    ): Boolean = performIncrementalSync(onProgress)

    private suspend fun performFullSync(
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit
    ): Boolean = performApiFullSync(onProgress)

    private suspend fun performApiFullSync(
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit
    ): Boolean = coroutineScope {
        val totalCount = loader.getTotalStationCount() ?: 0
        var currentLoaded = 0
        val chunkSize = 1000 // Exakt 1.000 Sender pro Abfrage (wie gewünscht)
        val parallelBatches = 1 // Sequenziell: Immer genau 1 Anfrage nach der anderen

        reportProgress(0, totalCount, mode = "full", onProgress = onProgress)

        while (totalCount == 0 || currentLoaded < totalCount) {
            coroutineContext.ensureActive()

            val tasks = (0 until parallelBatches).mapNotNull { batchIdx ->
                val offset = currentLoaded + (batchIdx * chunkSize)
                if (totalCount == 0 || offset < totalCount) {
                    async(Dispatchers.IO) {
                        loader.getStationsChunk(offset = offset, limit = chunkSize)
                    }
                } else null
            }

            val results = tasks.awaitAll()
            var batchCount = 0

            for (chunk in results) {
                if (!chunk.isNullOrEmpty()) {
                    val entities = chunk.map { it.toEntity() }
                    database.stationDao().syncBatch(entities)
                    batchCount += chunk.size
                }
            }

            if (batchCount == 0) {
                // No more stations returned from API
                break
            }

            currentLoaded += batchCount
            reportProgress(currentLoaded, totalCount, mode = "full", onProgress = onProgress)

            // 200 ms Pause zwischen den API-Abfragen: Entlastet den Radio-Browser API-Server
            delay(200)
        }

        if (currentLoaded == 0) {
            Log.e(TAG, "Full API sync failed: 0 stations received from all endpoints")
            val errorMsg = getStringSafe(com.ounben.amaradio.R.string.database_error_failed, "Database sync failed")
            _progressFlow.value = DatabaseSyncState.Error(errorMsg)
            return@coroutineScope false
        }

        saveLastSyncTimestamp()
        val finalSyncTime = readLastSyncTimestamp()
        _progressFlow.value = DatabaseSyncState.Success("Full sync completed", finalSyncTime)
        Log.i(TAG, "Full API sync completed with $currentLoaded stations")
        true
    }

    private suspend fun performIncrementalSync(
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit
    ): Boolean = coroutineScope {
        val maxIncrementalLimit = 1000 // Inkrementell: 1.000 neueste Änderungen in einem einzigen Aufruf laden

        reportProgress(0, maxIncrementalLimit, mode = "incremental", onProgress = onProgress)

        coroutineContext.ensureActive()

        val changed = loader.getStationsLastChange(offset = 0, limit = maxIncrementalLimit)
        if (changed == null) {
            Log.e(TAG, "Incremental sync failed: could not load changes from any server")
            val errorMsg = getStringSafe(com.ounben.amaradio.R.string.database_error_failed, "Database sync failed")
            _progressFlow.value = DatabaseSyncState.Error(errorMsg)
            return@coroutineScope false
        }

        if (changed.isNotEmpty()) {
            val entities = changed.map { it.toEntity() }
            database.stationDao().syncBatch(entities)

            reportProgress(entities.size, maxIncrementalLimit, mode = "incremental", onProgress = onProgress)
        } else {
            reportProgress(0, maxIncrementalLimit, mode = "incremental", onProgress = onProgress)
        }

        saveLastSyncTimestamp()
        val finalSyncTime = readLastSyncTimestamp()
        _progressFlow.value = DatabaseSyncState.Success("Incremental sync completed", finalSyncTime)
        Log.i(TAG, "Incremental sync completed (${changed.size} stations updated)")
        true
    }

    private fun reportProgress(
        current: Int,
        total: Int,
        mode: String,
        onProgress: (current: Int, total: Int, formattedText: String) -> Unit
    ) {
        val text = try {
            val formattedCurrent = numberFormat.format(current)
            if (total > 0 && current > 0) {
                val formattedTotal = numberFormat.format(total)
                appContext.getString(com.ounben.amaradio.R.string.database_progress_format, formattedCurrent, formattedTotal)
            } else if (current > 0) {
                appContext.getString(com.ounben.amaradio.R.string.database_stations_loaded, formattedCurrent)
            } else {
                appContext.getString(com.ounben.amaradio.R.string.database_downloading)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to format sync progress text", t)
            "$current"
        }

        _progressFlow.value = DatabaseSyncState.Running(
            current = current,
            total = total,
            formattedProgress = text,
            mode = mode
        )
        try {
            onProgress(current, total, text)
        } catch (t: Throwable) {
            Log.w(TAG, "Progress callback failed", t)
        }
    }

    private fun saveLastSyncTimestamp() {
        try {
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            prefs.edit().putString("last_db_sync_time", nowStr).apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to persist last_db_sync_time", t)
        }
    }

    private fun readLastSyncTimestamp(): String {
        return try {
            prefs.getString("last_db_sync_time", "Just now") ?: "Just now"
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read last_db_sync_time", t)
            "Just now"
        }
    }

    private fun getStringSafe(resId: Int, fallback: String): String {
        return try {
            appContext.getString(resId)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to resolve string resource $resId", t)
            fallback
        }
    }
}
