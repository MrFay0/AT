package com.asfi.telecom.admin.net

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import java.util.concurrent.Executors

/**
 * Debounced background auto-sync coordinator for multi-phone latest-change-wins sync.
 * Runs off the UI thread so local SQLite saves remain instant (API 16+ safe).
 */
class AutoSyncManager(
    private val context: Context,
    private val prefs: SessionPrefs,
    private val db: AsfiDbHelper,
    private val cloud: FirestoreRestClient
) {
    enum class SyncState { IDLE, SYNCING, OFFLINE, ERROR }

    @Volatile
    var state: SyncState = SyncState.IDLE
        private set

    var onStateChanged: ((SyncState, Boolean) -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }.apply {
            isDaemon = true
            name = "asfi-auto-sync"
        }
    }

    private var pushScheduled = false
    private val debouncedPushRunnable = Runnable {
        pushScheduled = false
        syncNow(pull = false, push = true)
    }

    init {
        db.onLocalMutation = {
            schedulePushAfterEdit()
        }
    }

    fun isOnline(): Boolean {
        return try {
            @Suppress("DEPRECATION")
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            @Suppress("DEPRECATION")
            val info = cm?.activeNetworkInfo
            @Suppress("DEPRECATION")
            info != null && info.isConnected
        } catch (_: Exception) {
            true
        }
    }

    fun schedulePushAfterEdit() {
        if (!prefs.isCloudSignedIn) return
        if (!pushScheduled) {
            pushScheduled = true
            mainHandler.postDelayed(debouncedPushRunnable, 2500L)
        }
    }

    fun syncOnLaunchIfNeeded() {
        if (!prefs.isCloudSignedIn) return
        val now = System.currentTimeMillis()
        if (now - prefs.lastAutoSyncMs < 15_000L) return
        mainHandler.postDelayed({
            syncNow(pull = true, push = true)
        }, 900L)
    }

    fun syncNow(pull: Boolean = true, push: Boolean = true, onComplete: ((FirestoreRestClient.SyncResult) -> Unit)? = null) {
        if (!isOnline()) {
            state = SyncState.OFFLINE
            notifyState(false)
            onComplete?.invoke(FirestoreRestClient.SyncResult(false, "Offline — changes saved locally."))
            return
        }
        if (state == SyncState.SYNCING) return
        state = SyncState.SYNCING
        notifyState(false)

        executor.execute {
            var pulledCount = 0
            var pushedCount = 0
            var ok = true
            val msgs = ArrayList<String>()

            if (push && prefs.isCloudSignedIn && db.pendingSyncCount() > 0) {
                val p = cloud.pushPending()
                pushedCount = p.pushedCount
                if (!p.success) {
                    ok = false
                    msgs.add(p.message)
                } else if (pushedCount > 0) {
                    msgs.add("Pushed $pushedCount")
                }
            }
            if (pull) {
                val r = cloud.pullAll()
                pulledCount = r.pulledCount
                if (!r.success) {
                    ok = false
                    msgs.add(r.message)
                } else if (pulledCount > 0) {
                    msgs.add("Updated $pulledCount")
                }
            }

            prefs.lastAutoSyncMs = System.currentTimeMillis()
            if (ok) prefs.lastSyncError = "" else prefs.lastSyncError = msgs.firstOrNull() ?: "Sync error"
            state = if (ok) SyncState.IDLE else SyncState.ERROR

            val finalMsg = when {
                msgs.isNotEmpty() -> msgs.joinToString(" · ")
                ok -> "Everything is up to date."
                else -> "Sync error"
            }
            val result = FirestoreRestClient.SyncResult(ok, finalMsg, pulledCount, pushedCount)
            mainHandler.post {
                notifyState(pulledCount > 0)
                onComplete?.invoke(result)
            }
        }
    }

    private fun notifyState(dataChanged: Boolean) {
        mainHandler.post {
            onStateChanged?.invoke(state, dataChanged)
        }
    }
}
