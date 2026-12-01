package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class TunnelTrafficSnapshot(
    val localPort: Int,
    val upstreamDisplay: String,
    val killSwitchEnabled: Boolean,
    val activeConnections: Int,
    val totalConnections: Long,
    val txBytes: Long,
    val rxBytes: Long,
    val lastError: String?
)

/**
 * Per-Profile local loopback SOCKS5 proxy server (127.0.0.1:<ephemeralPort>).
 *
 * - Accepts SOCKS5 (RFC 1928) from GeckoView with remote DNS (ATYP=0x03).
 * - Forwards to an atomically hot-swappable upstream dynamic/static proxy endpoint.
 * - Enforces Kill Switch (never falls back to direct mobile network on upstream failure).
 * - Enforces local/LAN port scan protection at the socket layer.
 */
class LocalSocks5Server(
    initialEndpoint: ResolvedProxyEndpoint,
    @Volatile var killSwitchEnabled: Boolean = true,
    @Volatile var blockLocalTargets: Boolean = true,
    @Volatile var allowedLocalPorts: Set<Int> = emptySet()
) {
    private val upstreamRef = AtomicReference(initialEndpoint)
    private val upstreamGen = AtomicLong(0L)
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val threadCounter = AtomicInteger(0)
    private val executor: ExecutorService = ThreadPoolExecutor(
        4,
        160,
        30L,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        ThreadFactory { r ->
            Thread(r, "pb-socks5-${threadCounter.incrementAndGet()}").apply { isDaemon = true }
        }
    )
    private val openSockets: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap())

    private val activeConnections = AtomicInteger(0)
    private val totalConnections = AtomicLong(0)
    private val txBytes = AtomicLong(0)
    private val rxBytes = AtomicLong(0)
    private val lastErrorRef = AtomicReference<String?>(null)

    var localPort: Int = -1
        private set

    fun start(): Int {
        if (running.getAndSet(true)) return localPort
        val ss = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        localPort = ss.localPort

        executor.execute {
            while (running.get()) {
                val client = try {
                    ss.accept()
                } catch (_: IOException) {
                    break
                }
                try {
                    executor.execute { handleClient(client) }
                } catch (_: RejectedExecutionException) {
                    runCatching { client.close() }
                }
            }
        }
        return localPort
    }

    /**
     * Atomically switches the upstream dynamic IP without restarting GeckoView.
     */
    fun swapUpstream(newEndpoint: ResolvedProxyEndpoint, dropExistingConnections: Boolean = true) {
        upstreamGen.incrementAndGet()
        upstreamRef.set(newEndpoint)
        lastErrorRef.set(null)
        if (dropExistingConnections) {
            openSockets.forEach { runCatching { it.close() } }
            openSockets.clear()
        }
    }

    fun currentUpstream(): ResolvedProxyEndpoint = upstreamRef.get()

    fun snapshot(): TunnelTrafficSnapshot = TunnelTrafficSnapshot(
        localPort = localPort,
        upstreamDisplay = upstreamRef.get().maskedDisplay(),
        killSwitchEnabled = killSwitchEnabled,
        activeConnections = activeConnections.get(),
        totalConnections = totalConnections.get(),
        txBytes = txBytes.get(),
        rxBytes = rxBytes.get(),
        lastError = lastErrorRef.get()
    )

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { serverSocket?.close() }
        openSockets.forEach { runCatching { it.close() } }
        openSockets.clear()
        executor.shutdownNow()
    }

    private fun handleClient(client: Socket) {
        openSockets.add(client)
        activeConnections.incrementAndGet()
        totalConnections.incrementAndGet()
        var upstream: Socket? = null
        try {
            client.tcpNoDelay = true
            client.soTimeout = 15_000
            val input = DataInputStream(BufferedInputStream(client.getInputStream()))
            val output = client.getOutputStream()

            // 1. SOCKS5 Greeting
            val ver = input.readUnsignedByte()
            if (ver != 0x05) return
            val nMethods = input.readUnsignedByte()
            val methods = ByteArray(nMethods)
            input.readFully(methods)
            output.write(byteArrayOf(0x05, 0x00)) // No auth required on loopback
            output.flush()

            // 2. SOCKS5 Request
            val reqVer = input.readUnsignedByte()
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            if (reqVer != 0x05 || cmd != 0x01) {
                sendSocksReply(output, 0x07) // Command not supported
                return
            }

            val targetHost = when (atyp) {
                0x01 -> {
                    val addr = ByteArray(4)
                    input.readFully(addr)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                0x03 -> {
                    val len = input.readUnsignedByte()
                    val domain = ByteArray(len)
                    input.readFully(domain)
                    String(domain, StandardCharsets.UTF_8)
                }
                0x04 -> {
                    val addr = ByteArray(16)
                    input.readFully(addr)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                else -> {
                    sendSocksReply(output, 0x08) // Address type not supported
                    return
                }
            }
            val targetPort = input.readUnsignedShort()

            // 3. Port Scan Protection: block webpage probes against loopback/LAN (except whitelisted ports)
            if (blockLocalTargets && UpstreamDialer.isLocalOrPrivateTarget(targetHost) && targetPort !in allowedLocalPorts) {
                sendSocksReply(output, 0x02) // Connection not allowed by ruleset
                return
            }

            // 4. Dial upstream with Kill Switch & generation isolation guarantee
            val myGen = upstreamGen.get()
            val endpoint = upstreamRef.get()
            if (!endpoint.isValid && killSwitchEnabled) {
                lastErrorRef.set("Kill Switch 已熔断：无可用动态代理节点")
                sendSocksReply(output, 0x05)
                return
            }

            upstream = try {
                UpstreamDialer.dial(endpoint, targetHost, targetPort, connectTimeoutMs = 12_000, soTimeoutMs = 0)
            } catch (e: Exception) {
                lastErrorRef.set("${endpoint.maskedDisplay()} -> ${e.message}")
                if (killSwitchEnabled || endpoint.isDirect) {
                    sendSocksReply(output, 0x04) // Host unreachable (NEVER leak direct)
                    return
                } else {
                    UpstreamDialer.dial(ResolvedProxyEndpoint(isDirect = true), targetHost, targetPort)
                }
            }

            // If a dynamic IP hot-swap occurred while dialing the old IP, abort so zero stale-IP traffic leaks!
            if (myGen != upstreamGen.get() || !running.get()) {
                sendSocksReply(output, 0x04)
                return
            }

            openSockets.add(upstream)
            client.soTimeout = 0
            sendSocksReply(output, 0x00) // Succeeded

            // 5. Full-duplex streaming relay with bounded teardown (zero half-open thread leaks)
            val upSock = upstream
            val t1 = executor.submit {
                pipe(input, upSock.getOutputStream(), txBytes)
                runCatching { upSock.shutdownOutput() }
            }
            pipe(upSock.getInputStream(), output, rxBytes)
            runCatching { client.shutdownOutput() }
            runCatching { client.shutdownInput() }
            try {
                t1.get(3, TimeUnit.SECONDS)
            } catch (_: Exception) {
                t1.cancel(true)
            }
        } catch (_: Exception) {
            // Normal close or timeout
        } finally {
            openSockets.remove(client)
            upstream?.let {
                openSockets.remove(it)
                runCatching { it.close() }
            }
            runCatching { client.close() }
            activeConnections.decrementAndGet()
        }
    }

    private fun pipe(input: InputStream, output: OutputStream, counter: AtomicLong) {
        val buf = ByteArray(16_384)
        try {
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                output.flush()
                counter.addAndGet(n.toLong())
            }
        } catch (_: IOException) {
            // Socket closed
        }
    }

    private fun sendSocksReply(output: OutputStream, replyCode: Int) {
        output.write(
            byteArrayOf(
                0x05,
                replyCode.toByte(),
                0x00,
                0x01,
                0x00, 0x00, 0x00, 0x00,
                0x00, 0x00
            )
        )
        output.flush()
    }
}
