package com.asfi.telecom.admin.net

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import java.util.concurrent.Executors

/**
 * Always-online background auto-sync coordinator for multi-phone latest-change-wins sync.
 * Runs off the UI thread so local SQLite saves remain instant (API 16+ safe).
 *
 * Features:
 * - Debounced push (2s) immediately after every local edit when connected.
 * - Live foreground polling loop (every 30s) while the app is unlocked & visible.
 * - Automatic connectivity-restore flush the moment Wi-Fi or mobile data reconnects.
 * - Exponential backoff retry on transient errors (10s -> 20s -> 40s -> 60s).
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

    private var foregroundActive = false
    private var receiverRegistered = false
    private var pushScheduled = false
    private var retryScheduled = false
    private var retryDelayMs = INITIAL_RETRY_MS

    private val debouncedPushRunnable = Runnable {
        pushScheduled = false
        syncNow(pull = false, push = true)
    }

    private val foregroundPollRunnable = object : Runnable {
        override fun run() {
            if (!foregroundActive) return
            if (isOnline() && state != SyncState.SYNCING) {
                syncNow(pull = true, push = prefs.isCloudSignedIn)
            }
            mainHandler.postDelayed(this, FOREGROUND_POLL_MS)
        }
    }

    private val retryRunnable = Runnable {
        retryScheduled = false
        if (!foregroundActive) return@Runnable
        if (isOnline() && state != SyncState.SYNCING) {
            syncNow(pull = true, push = prefs.isCloudSignedIn)
        }
    }

    @Suppress("DEPRECATION")
    private val connectivityReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (isOnline()) {
                retryDelayMs = INITIAL_RETRY_MS
                if (foregroundActive && state != SyncState.SYNCING) {
                    mainHandler.postDelayed({
                        if (foregroundActive && state != SyncState.SYNCING) {
                            syncNow(pull = true, push = prefs.isCloudSignedIn)
                        }
                    }, 800L)
                }
            } else {
                state = SyncState.OFFLINE
                notifyState(false)
            }
        }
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

    @Suppress("DEPRECATION")
    fun startForegroundLoop() {
        if (foregroundActive) return
        foregroundActive = true
        retryDelayMs = INITIAL_RETRY_MS
        if (!receiverRegistered) {
            try {
                context.registerReceiver(
                    connectivityReceiver,
                    IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
                )
                receiverRegistered = true
            } catch (_: Exception) {
                // Ignore if broadcast registration is restricted on a specific OS build
            }
        }
        mainHandler.removeCallbacks(foregroundPollRunnable)
        mainHandler.postDelayed(foregroundPollRunnable, FOREGROUND_POLL_MS)
    }

    fun stopForegroundLoop() {
        foregroundActive = false
        mainHandler.removeCallbacks(foregroundPollRunnable)
        mainHandler.removeCallbacks(retryRunnable)
        retryScheduled = false
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(connectivityReceiver)
            } catch (_: Exception) {
                // Already unregistered
            }
            receiverRegistered = false
        }
    }

    fun schedulePushAfterEdit() {
        if (!prefs.isCloudSignedIn) return
        if (!pushScheduled) {
            pushScheduled = true
            mainHandler.postDelayed(debouncedPushRunnable, EDIT_DEBOUNCE_MS)
        }
    }

    fun syncOnLaunchIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - prefs.lastAutoSyncMs < LAUNCH_COOLDOWN_MS) return
        mainHandler.postDelayed({
            syncNow(pull = true, push = prefs.isCloudSignedIn)
        }, 700L)
    }

    fun connectWithTokenAsync(rawToken: String, onComplete: (FirestoreRestClient.SyncResult) -> Unit) {
        if (!isOnline()) {
            onComplete(FirestoreRestClient.SyncResult(false, "Offline — connect to internet first."))
            return
        }
        executor.execute {
            val res = cloud.signInWithToken(rawToken, "")
            mainHandler.post {
                if (res.success) {
                    retryDelayMs = INITIAL_RETRY_MS
                    notifyState(false)
                    syncNow(pull = true, push = true) { syncRes ->
                        val msg = if (syncRes.success) {
                            "${res.message} · ${syncRes.message}"
                        } else {
                            "${res.message} · ${syncRes.message}"
                        }
                        onComplete(FirestoreRestClient.SyncResult(true, msg, syncRes.pulledCount, syncRes.pushedCount))
                    }
                } else {
                    onComplete(res)
                }
            }
        }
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
            val pendingCount = db.pendingSyncCount()

            if (push && pendingCount > 0) {
                if (prefs.isCloudSignedIn) {
                    val p = cloud.pushPending()
                    pushedCount = p.pushedCount
                    if (!p.success) {
                        ok = false
                        msgs.add(p.message)
                    } else if (pushedCount > 0) {
                        msgs.add("Pushed $pushedCount")
                    }
                } else {
                    msgs.add("$pendingCount local change(s) kept offline (connect cloud to upload)")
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
            if (ok) {
                prefs.lastSyncError = ""
                retryDelayMs = INITIAL_RETRY_MS
                state = SyncState.IDLE
            } else {
                prefs.lastSyncError = msgs.firstOrNull() ?: "Sync error"
                state = SyncState.ERROR
                scheduleRetry()
            }

            val finalMsg = when {
                msgs.isNotEmpty() -> msgs.joinToString(" · ")
                ok && !prefs.isCloudSignedIn -> "Public catalog up to date (connect cloud to write)."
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

    private fun scheduleRetry() {
        if (!foregroundActive || retryScheduled) return
        retryScheduled = true
        val delay = retryDelayMs
        retryDelayMs = (retryDelayMs * 2L).coerceAtMost(MAX_RETRY_MS)
        mainHandler.postDelayed(retryRunnable, delay)
    }

    private fun notifyState(dataChanged: Boolean) {
        mainHandler.post {
            onStateChanged?.invoke(state, dataChanged)
        }
    }

    companion object {
        private const val EDIT_DEBOUNCE_MS = 2_000L
        private const val LAUNCH_COOLDOWN_MS = 10_000L
        private const val FOREGROUND_POLL_MS = 30_000L
        private const val INITIAL_RETRY_MS = 10_000L
        private const val MAX_RETRY_MS = 60_000L
    }
}
