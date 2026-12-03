package com.phonebrowser.app.browser

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates idempotent, direct loopback `POST /slot_closed` delivery for `:browser0`
 * across both normal `GeckoRuntime.Delegate.onShutdown()` / timeout fallback completion
 * and a JVM shutdown-hook safety net (in case Gecko or ART exits via `System.exit(0)`).
 *
 * Uses direct [HttpURLConnection] with [Proxy.NO_PROXY] (zero OkHttp pool/dispatcher
 * dependency and immune to system Wi-Fi HTTP proxy settings) so it executes reliably
 * both on short-lived worker threads and on JVM shutdown hook threads.
 */
internal class BrowserSlotCloseNotifier(
    private val postSlotClosed: (
        controlPort: Int,
        controlToken: String,
        profileId: String,
        slotIndex: Int,
        launchSeq: Long
    ) -> Boolean = { port, token, pid, slot, seq ->
        postSlotClosedDirect(
            controlPort = port,
            controlToken = token,
            profileId = pid,
            slotIndex = slot,
            launchSeq = seq
        )
    },
    private val registerRuntimeHook: (Thread) -> Unit = { hook ->
        Runtime.getRuntime().addShutdownHook(hook)
    },
    private val unregisterRuntimeHook: (Thread) -> Unit = { hook ->
        Runtime.getRuntime().removeShutdownHook(hook)
    }
) {
    private val notified = AtomicBoolean(false)
    private val hookLock = Any()
    private var registeredHook: Thread? = null

    fun hasNotified(): Boolean = notified.get()

    /**
     * Registers a JVM shutdown hook right before `GeckoRuntime.shutdown()` starts so that
     * if the runtime exits via `System.exit(0)` after XPCOM flush, `POST /slot_closed` still
     * runs synchronously once on the shutdown hook thread.
     */
    fun armShutdownHook(
        controlPort: Int,
        controlToken: String,
        profileId: String,
        slotIndex: Int,
        launchSeq: Long = -1L
    ) {
        if (controlPort <= 0 || profileId.isBlank() || notified.get()) return
        synchronized(hookLock) {
            if (registeredHook != null || notified.get()) return
            val hook = Thread(
                {
                    notifyOnceDirect(
                        controlPort = controlPort,
                        controlToken = controlToken,
                        profileId = profileId,
                        slotIndex = slotIndex,
                        launchSeq = launchSeq
                    )
                },
                "pb-slot-closed-hook"
            )
            runCatching {
                registerRuntimeHook(hook)
                registeredHook = hook
            }
        }
    }

    /**
     * Removes any armed JVM shutdown hook once normal `finalizeProcessExitAfterGeckoShutdown()`
     * has finished notifying the main process.
     */
    fun disarmShutdownHook() {
        val hook = synchronized(hookLock) {
            val existing = registeredHook
            registeredHook = null
            existing
        } ?: return
        runCatching { unregisterRuntimeHook(hook) }
    }

    /**
     * Sends `POST /slot_closed` synchronously on the calling thread at most once.
     * Safe to invoke from a JVM shutdown hook thread or background thread.
     */
    fun notifyOnceDirect(
        controlPort: Int,
        controlToken: String,
        profileId: String,
        slotIndex: Int,
        launchSeq: Long = -1L
    ): Boolean {
        if (controlPort <= 0 || profileId.isBlank()) return false
        if (!notified.compareAndSet(false, true)) return false
        return runCatching {
            postSlotClosed(controlPort, controlToken, profileId, slotIndex, launchSeq)
        }.getOrDefault(false)
    }

    /**
     * Sends `POST /slot_closed` on a short-lived worker thread (safe to call from the Android
     * main thread without `NetworkOnMainThreadException`) and waits up to [joinTimeoutMs].
     */
    fun notifyOnceOffMainThreadSync(
        controlPort: Int,
        controlToken: String,
        profileId: String,
        slotIndex: Int,
        launchSeq: Long = -1L,
        joinTimeoutMs: Long = 1_200L
    ): Boolean {
        if (controlPort <= 0 || profileId.isBlank()) return false
        if (!notified.compareAndSet(false, true)) return false
        val delivered = AtomicBoolean(false)
        val worker = Thread(
            {
                val ok = runCatching {
                    postSlotClosed(controlPort, controlToken, profileId, slotIndex, launchSeq)
                }.getOrDefault(false)
                delivered.set(ok)
            },
            "pb-slot-closed-notify"
        )
        worker.start()
        runCatching { worker.join(joinTimeoutMs.coerceAtLeast(1L)) }
        return delivered.get()
    }

    companion object {
        internal fun postSlotClosedDirect(
            controlPort: Int,
            controlToken: String,
            profileId: String,
            slotIndex: Int,
            launchSeq: Long = -1L,
            connectTimeoutMs: Int = 800,
            readTimeoutMs: Int = 1_200
        ): Boolean {
            if (controlPort <= 0 || profileId.isBlank()) return false
            val encId = URLEncoder.encode(profileId, "UTF-8")
            val seqParam = if (launchSeq > 0L) "&launchSeq=$launchSeq" else ""
            val url = URL("http://127.0.0.1:$controlPort/slot_closed?profileId=$encId&slot=$slotIndex$seqParam")
            val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
            return try {
                conn.requestMethod = "POST"
                conn.useCaches = false
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(0)
                conn.connectTimeout = connectTimeoutMs
                conn.readTimeout = readTimeoutMs
                conn.setRequestProperty("X-PB-Token", controlToken)
                conn.setRequestProperty("Connection", "close")
                conn.outputStream.use { /* empty POST body */ }
                val code = conn.responseCode
                runCatching {
                    (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { stream ->
                        stream.readBytes()
                    }
                }
                code in 200..299
            } finally {
                runCatching { conn.disconnect() }
            }
        }
    }
}
