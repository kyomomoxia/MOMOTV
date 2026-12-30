package app.orchard.tv.setup

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey

/**
 * Shared by the TV app, and the phone app, which reaches the TV over the home network with it.
 *
 * A small ADB client, for the TV to talk to its own ADB daemon (127.0.0.1:5555). It is what lets
 * MOMOTV be set up without a computer: the grants a home screen needs can only be given by ADB's
 * shell user, and once ADB debugging is on, that shell can be reached from the TV itself. The
 * owner still confirms it: the daemon shows its usual "Allow debugging?" dialog for a new key.
 *
 * Plain JVM code, no Android classes, so that the protocol is tested on a computer (LocalAdbTest).
 * It speaks the original protocol (RSA token signing), which every Android from 5.0 has on the
 * network port. The TLS "wireless debugging" of Android 11+ needs a pairing code and is not done
 * here: [NeedsPairing] says so.
 */
class LocalAdb private constructor(private val socket: Socket) : Closeable {
    /** Nothing listens on the port: ADB debugging is off. */
    class NotListening(cause: Throwable) : IOException("adbd is not listening", cause)
    /** Only TLS wireless debugging is offered. */
    class NeedsPairing : IOException("adbd asks for TLS (wireless debugging)")
    /** The owner chose Cancel, or nobody answered the dialog. */
    class NotAuthorized(message: String) : IOException(message)

    class Result(val exitCode: Int, val output: String) {
        val ok get() = exitCode == 0
    }

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private val input = DataInputStream(socket.getInputStream().buffered())
    private val output = socket.getOutputStream()
    private var nextId = 1
    /** The most the daemon takes in one message: 4 KB on Android 5 and 6, far more since. */
    private var peerMax = MAX_DATA

    private fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray = ByteArray(0)) {
        val header = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command).putInt(arg0).putInt(arg1).putInt(data.size)
            .putInt(data.sumOf { it.toInt() and 0xff }).putInt(command.inv())
        output.write(header.array() + data)
        output.flush()
    }

    private fun read(): Message {
        val header = ByteArray(HEADER).also { input.readFully(it) }
        val b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = b.getInt(); val arg0 = b.getInt(); val arg1 = b.getInt(); val size = b.getInt()
        b.getInt() // checksum: newer daemons send 0
        if (b.getInt() != command.inv()) throw IOException("not an ADB message")
        if (size < 0 || size > MAX_INCOMING) throw IOException("ADB message of $size bytes")
        return Message(command, arg0, arg1, ByteArray(size).also { input.readFully(it) })
    }

    private fun handshake(key: AdbKey, name: String, confirmMs: Int, onConfirm: () -> Unit) {
        send(CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
        var signed = false
        var offered = false
        while (true) {
            val m = try {
                read()
            } catch (e: SocketTimeoutException) {
                if (offered) throw NotAuthorized("nobody answered the dialog") else throw e
            } catch (e: IOException) {
                // Some daemons hang up on Cancel.
                if (offered) throw NotAuthorized("the daemon closed the connection") else throw e
            }
            when (m.command) {
                CNXN -> { peerMax = m.arg1.coerceIn(MAX_DATA, MAX_SEND); return }
                STLS -> throw NeedsPairing()
                AUTH -> {
                    if (m.arg0 != AUTH_TOKEN) throw IOException("unknown ADB auth type ${m.arg0}")
                    if (!signed) {
                        // A key the owner allowed before is let in without a dialog.
                        signed = true
                        send(AUTH, AUTH_SIGNATURE, 0, key.sign(m.data))
                    } else if (!offered) {
                        offered = true
                        socket.soTimeout = confirmMs
                        send(AUTH, AUTH_PUBLIC_KEY, 0, (key.publicLine(name) + "\u0000").toByteArray())
                        onConfirm()
                    } else throw NotAuthorized("the key was turned down")
                }
                else -> throw IOException("unexpected ADB message ${m.command.toString(16)}")
            }
        }
    }

    /** Runs [command] in the daemon's shell and waits for it, up to [quietMs] without a word from it. */
    fun shell(command: String, quietMs: Int = 0): Result {
        val usual = socket.soTimeout
        if (quietMs > 0) socket.soTimeout = quietMs
        try {
            return run(command)
        } finally {
            if (quietMs > 0) runCatching { socket.soTimeout = usual }
        }
    }

    private fun run(command: String): Result {
        val local = nextId++
        // The old shell service has no exit code of its own.
        val payload = "shell:$command; echo \"$EXIT\$?\"\u0000".toByteArray()
        require(payload.size <= MAX_DATA) { "command too long" }
        send(OPEN, local, 0, payload)
        val out = ByteArrayOutputStream()
        while (true) {
            val m = read()
            // Left over from an earlier stream.
            if (m.arg1 != local) continue
            when (m.command) {
                OKAY -> Unit
                WRTE -> { out.write(m.data); send(OKAY, local, m.arg0) }
                CLSE -> {
                    if (m.arg0 != 0) send(CLSE, local, m.arg0)
                    break
                }
            }
        }
        val text = out.toString("UTF-8").replace("\r\n", "\n")
        val at = text.lastIndexOf(EXIT)
        if (at < 0) return Result(-1, text.trim())
        return Result(text.substring(at + EXIT.length).trim().toIntOrNull() ?: -1, text.substring(0, at).trim())
    }

    /**
     * Writes [input], [size] bytes, to [path] on the TV over ADB's sync service. [onSent] hears how
     * many bytes have gone.
     */
    fun push(input: InputStream, size: Long, path: String, onSent: (Long) -> Unit = {}) {
        val local = nextId++
        send(OPEN, local, 0, "sync:\u0000".toByteArray())
        var remote = 0
        val said = ByteArrayOutputStream()
        // Each message waits for its OKAY; what the daemon says meanwhile is kept.
        fun settle() {
            while (true) {
                val m = read()
                if (m.arg1 != local) continue
                when (m.command) {
                    OKAY -> { remote = m.arg0; return }
                    WRTE -> { said.write(m.data); send(OKAY, local, m.arg0) }
                    CLSE -> throw IOException("the TV closed the transfer " + said.toString("UTF-8"))
                }
            }
        }
        settle()
        val buffer = ByteArrayOutputStream()
        fun flush(all: Boolean) {
            val bytes = buffer.toByteArray()
            var at = 0
            while (bytes.size - at >= peerMax || (all && at < bytes.size)) {
                val n = minOf(peerMax, bytes.size - at)
                send(WRTE, local, remote, bytes.copyOfRange(at, at + n))
                settle()
                at += n
            }
            buffer.reset()
            buffer.write(bytes, at, bytes.size - at)
        }
        fun word(name: String, n: Int) = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).put(name.toByteArray()).putInt(n).array()
        val target = "$path,33188".toByteArray()
        buffer.write(word("SEND", target.size) + target)
        val block = ByteArray(SYNC_BLOCK)
        var sent = 0L
        while (true) {
            var n = 0
            while (n < block.size) { val r = input.read(block, n, block.size - n); if (r < 0) break; n += r }
            if (n == 0) break
            buffer.write(word("DATA", n))
            buffer.write(block, 0, n)
            flush(all = false)
            sent += n
            onSent(sent)
        }
        if (size >= 0 && sent != size) throw IOException("read $sent of $size bytes")
        buffer.write(word("DONE", (System.currentTimeMillis() / 1000).toInt()))
        flush(all = true)
        while (said.size() < 8) {
            val m = read()
            if (m.arg1 != local) continue
            when (m.command) {
                WRTE -> { said.write(m.data); send(OKAY, local, m.arg0) }
                CLSE -> break
            }
        }
        val answer = said.toByteArray()
        if (answer.size < 4 || String(answer, 0, 4) != "OKAY") throw IOException("the TV could not keep the file: " + String(answer.drop(8).toByteArray()))
        send(WRTE, local, remote, word("QUIT", 0))
        send(CLSE, local, remote)
    }

    override fun close() = runCatching { socket.close() }.let { }

    companion object {
        private const val HEADER = 24
        private const val VERSION = 0x01000000
        /** What Android 5's daemon takes in one message. */
        private const val MAX_DATA = 4096
        /** What is sent at once to a daemon that takes more. */
        private const val MAX_SEND = 128 * 1024
        /** The sync service's own limit for one block. */
        private const val SYNC_BLOCK = 64 * 1024
        private const val MAX_INCOMING = 1024 * 1024
        private const val EXIT = "MOMOTV_EXIT="

        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val CLSE = 0x45534c43
        private const val WRTE = 0x45545257
        private const val STLS = 0x534c5453
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_PUBLIC_KEY = 3

        /**
         * Connects and signs in. [onConfirm] is called when the daemon is about to ask the owner on
         * the screen, who then has [confirmMs]. Blocking; not for the main thread.
         */
        fun connect(
            key: AdbKey,
            name: String,
            host: String = "127.0.0.1",
            port: Int = 5555,
            replyMs: Int = 20_000,
            confirmMs: Int = 120_000,
            onConfirm: () -> Unit = {},
        ): LocalAdb {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, port), 3_000)
            } catch (e: IOException) {
                socket.close()
                throw NotListening(e)
            }
            socket.soTimeout = replyMs
            socket.tcpNoDelay = true
            val adb = LocalAdb(socket)
            try {
                adb.handshake(key, name, confirmMs, onConfirm)
                socket.soTimeout = replyMs
                return adb
            } catch (e: EOFException) {
                adb.close()
                throw IOException("the daemon hung up", e)
            } catch (e: Throwable) {
                adb.close()
                throw e
            }
        }
    }
}

/** The RSA key ADB knows this copy of MOMOTV by, in the forms the daemon wants. */
class AdbKey(private val modulus: BigInteger, private val exponent: BigInteger, private val privateExponent: BigInteger) {
    /** The token signed as a SHA-1 digest (PKCS #1 v1.5), by hand: no provider to differ by firmware. */
    fun sign(token: ByteArray): ByteArray {
        val tail = SHA1_INFO + token
        val padded = ByteArray(BYTES) { 0xff.toByte() }
        padded[0] = 0
        padded[1] = 1
        padded[BYTES - tail.size - 1] = 0
        tail.copyInto(padded, BYTES - tail.size)
        return bigEndian(BigInteger(1, padded).modPow(privateExponent, modulus))
    }

    /** "<base64 of Android's RSAPublicKey struct> <name>", as in adbkey.pub. */
    fun publicLine(name: String): String = base64(struct()) + " " + name

    private fun struct(): ByteArray {
        val word = BigInteger.ONE.shiftLeft(32)
        val r2 = BigInteger.ONE.shiftLeft(BYTES * 8 * 2).mod(modulus)
        return ByteBuffer.allocate(4 + 4 + BYTES + BYTES + 4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(BYTES / 4)
            .putInt(word.subtract(modulus.modInverse(word)).toInt())
            .put(bigEndian(modulus).reversedArray())
            .put(bigEndian(r2).reversedArray())
            .putInt(exponent.toInt())
            .array()
    }

    /** To keep in the app's private storage. */
    fun save(): String = listOf(modulus, exponent, privateExponent).joinToString("\n") { it.toString(16) }

    companion object {
        private const val BYTES = 256
        private val SHA1_INFO = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

        fun generate(): AdbKey {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(BYTES * 8) }.generateKeyPair()
            val public = pair.public as RSAPublicKey
            return AdbKey(public.modulus, public.publicExponent, (pair.private as RSAPrivateKey).privateExponent)
        }

        fun load(saved: String): AdbKey? = runCatching {
            val (n, e, d) = saved.trim().split('\n').map { BigInteger(it, 16) }
            AdbKey(n, e, d).takeIf { n.bitLength() == BYTES * 8 }
        }.getOrNull()

        private fun bigEndian(n: BigInteger): ByteArray {
            val raw = n.toByteArray()
            return ByteArray(BYTES).also { out ->
                val from = maxOf(0, raw.size - BYTES)
                raw.copyInto(out, BYTES - (raw.size - from), from)
            }
        }

        /** java.util.Base64 needs Android 8. */
        internal fun base64(data: ByteArray): String = buildString((data.size + 2) / 3 * 4) {
            val abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            for (i in data.indices step 3) {
                fun at(k: Int) = if (k < data.size) data[k].toInt() and 0xff else 0
                val v = (at(i) shl 16) or (at(i + 1) shl 8) or at(i + 2)
                append(abc[v shr 18 and 63]).append(abc[v shr 12 and 63])
                append(if (i + 1 < data.size) abc[v shr 6 and 63] else '=')
                append(if (i + 2 < data.size) abc[v and 63] else '=')
            }
        }
    }
}
