package app.orchard.tv.setup

import java.io.DataInputStream
import java.math.BigInteger
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** LocalAdb against a stand-in for the TV's daemon, which checks the signatures with Java's own RSA. */
class LocalAdbTest {
    private enum class Owner { Allows, Cancels, IsAway }

    /** One connection of an adbd: old protocol, [known] keys let in without asking. */
    private class Daemon(
        val owner: Owner = Owner.Allows,
        val tls: Boolean = false,
        val known: MutableSet<BigInteger> = mutableSetOf(),
        val run: (String) -> String = { "" },
    ) : AutoCloseable {
        val server = ServerSocket(0)
        var asked = 0
        val commands = mutableListOf<String>()
        @Volatile var broken: Throwable? = null
        private val worker = thread(isDaemon = true) {
            runCatching { while (true) server.accept().use { serve(it) } }.onFailure { if (!server.isClosed) broken = it }
        }

        private class Msg(val name: String, val a: Int, val b: Int, val data: ByteArray)

        private fun Socket.send(name: String, a: Int, b: Int, data: ByteArray = ByteArray(0)) {
            val cmd = ByteBuffer.wrap(name.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
            getOutputStream().write(
                ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN).putInt(cmd).putInt(a).putInt(b)
                    .putInt(data.size).putInt(data.sumOf { it.toInt() and 0xff }).putInt(cmd.inv()).put(data).array(),
            )
        }

        private fun DataInputStream.msg(): Msg {
            val h = ByteBuffer.wrap(ByteArray(24).also { readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)
            val cmd = h.int; val a = h.int; val b = h.int; val size = h.int; val sum = h.int
            check(h.int == cmd.inv()) { "magic" }
            check(size <= 4096) { "more than Android 5 takes: $size" }
            val data = ByteArray(size).also { readFully(it) }
            check(data.sumOf { it.toInt() and 0xff } == sum) { "checksum" }
            return Msg(String(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(cmd).array()), a, b, data)
        }

        private fun serve(s: Socket) {
            val input = DataInputStream(s.getInputStream())
            check(input.msg().name == "CNXN")
            if (tls) { s.send("STLS", 0x01000000, 0); runCatching { input.read() }; return }
            val token = ByteArray(20) { (it * 11).toByte() }
            s.send("AUTH", 1, 0, token)
            val signed = input.msg()
            check(signed.name == "AUTH" && signed.a == 2)
            if (known.none { verifies(it, token, signed.data) }) {
                s.send("AUTH", 1, 0, token)
                val offer = input.msg()
                check(offer.name == "AUTH" && offer.a == 3)
                val n = parse(String(offer.data).trimEnd('\u0000'))
                check(verifies(n, token, signed.data)) { "the offered key did not sign the token" }
                asked++
                when (owner) {
                    Owner.Allows -> known += n
                    Owner.Cancels -> return
                    Owner.IsAway -> { runCatching { input.read() }; return }
                }
            }
            s.send("CNXN", 0x01000001, 4096, "device::".toByteArray())
            var remote = 100
            while (true) {
                val open = runCatching { input.msg() }.getOrNull() ?: return
                if (open.name != "OPEN") continue
                if (String(open.data).startsWith("sync:")) { sync(s, input, open.a, ++remote); continue }
                val line = String(open.data).trimEnd('\u0000').removePrefix("shell:")
                val command = line.substringBeforeLast("; echo")
                commands += command
                remote++
                s.send("OKAY", remote, open.a)
                val refused = command.contains("BAD")
                val text = run(command) + "MOMOTV_EXIT=" + (if (refused) 255 else 0) + "\r\n"
                // In two pieces, each waiting for its OKAY.
                for (piece in text.chunked(text.length / 2 + 1)) {
                    s.send("WRTE", remote, open.a, piece.toByteArray())
                    val ok = input.msg()
                    check(ok.name == "OKAY" && ok.a == open.a && ok.b == remote)
                }
                s.send("CLSE", remote, open.a)
                check(input.msg().name == "CLSE")
            }
        }

        val files = mutableMapOf<String, ByteArray>()

        /** adbd's sync service, as far as a push goes. */
        private fun sync(s: Socket, input: DataInputStream, peer: Int, remote: Int) {
            s.send("OKAY", remote, peer)
            val got = java.io.ByteArrayOutputStream()
            fun int(b: ByteArray, at: Int) = ByteBuffer.wrap(b, at, 4).order(ByteOrder.LITTLE_ENDIAN).int
            var at = 0
            var path = ""
            val file = java.io.ByteArrayOutputStream()
            while (true) {
                val m = runCatching { input.msg() }.getOrNull() ?: return
                if (m.name == "CLSE") return
                if (m.name != "WRTE") continue
                got.write(m.data)
                s.send("OKAY", remote, peer)
                val b = got.toByteArray()
                while (b.size - at >= 8) {
                    val word = String(b, at, 4)
                    val n = int(b, at + 4)
                    if (word == "SEND" || word == "DATA") {
                        check(n <= 65536) { "block of $n" }
                        if (b.size - at < 8 + n) break
                        if (word == "SEND") path = String(b, at + 8, n) else file.write(b, at + 8, n)
                        at += 8 + n
                    } else {
                        at += 8
                        if (word == "DONE") {
                            files[path.substringBefore(',')] = file.toByteArray()
                            val full = path.contains("full")
                            val answer = if (full) "FAIL".toByteArray() + byteArrayOf(8, 0, 0, 0) + "no space".toByteArray() else "OKAY".toByteArray() + ByteArray(4)
                            s.send("WRTE", remote, peer, answer)
                            check(input.msg().name == "OKAY")
                        }
                    }
                }
            }
        }

        /** The key as the daemon reads it: Android's RSAPublicKey struct. */
        private fun parse(line: String): BigInteger {
            val (b64, name) = line.split(' ')
            check(name == "MOMOTV")
            val b = ByteBuffer.wrap(Base64.getDecoder().decode(b64)).order(ByteOrder.LITTLE_ENDIAN)
            check(b.remaining() == 524 && b.int == 64)
            val inv = b.int
            val n = BigInteger(1, ByteArray(256).also { b.get(it) }.reversedArray())
            val rr = BigInteger(1, ByteArray(256).also { b.get(it) }.reversedArray())
            check(n.toInt() * inv == -1) { "n0inv" }
            check(rr == BigInteger.TWO.pow(4096).mod(n)) { "rr" }
            check(b.int == 65537)
            return n
        }

        private fun verifies(n: BigInteger, token: ByteArray, signature: ByteArray): Boolean {
            val public = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, BigInteger.valueOf(65537)))
            val info = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)
            return Signature.getInstance("NONEwithRSA").run { initVerify(public); update(info + token); verify(signature) }
        }

        override fun close() { server.close(); worker.join(1000); broken?.let { throw AssertionError("daemon", it) } }
    }

    private val key = AdbKey.generate()
    private fun connect(d: Daemon, confirmMs: Int = 5_000, onConfirm: () -> Unit = {}) =
        LocalAdb.connect(key, "MOMOTV", port = d.server.localPort, replyMs = 5_000, confirmMs = confirmMs, onConfirm = onConfirm)

    @Test fun asksOnceThenRunsCommands() = Daemon(run = { if (it == "id") "uid=2000(shell)\r\n" else "" }).use { d ->
        var confirms = 0
        connect(d, onConfirm = { confirms++ }).use { adb ->
            val id = adb.shell("id")
            assertTrue(id.ok)
            assertEquals("uid=2000(shell)", id.output)
            val bad = adb.shell("appops set x BAD allow")
            assertFalse(bad.ok)
            assertEquals(255, bad.exitCode)
        }
        // Known now: no second dialog.
        connect(d, onConfirm = { confirms++ }).use { assertTrue(it.shell("true").ok) }
        assertEquals(1, confirms)
        assertEquals(1, d.asked)
        assertEquals(listOf("id", "appops set x BAD allow", "true"), d.commands)
    }

    @Test fun longOutputArrivesWhole() {
        val long = "x".repeat(6000) + "\n"
        Daemon(run = { long }).use { d -> connect(d).use { assertEquals(6000, it.shell("cat").output.length) } }
    }

    @Test fun pushesAFileWhole() = Daemon().use { d ->
        val data = ByteArray(200_003) { (it * 31 + it / 257).toByte() }
        connect(d).use { adb ->
            var sent = 0L
            adb.push(data.inputStream(), data.size.toLong(), "/data/local/tmp/a.apk") { sent = it }
            assertEquals(data.size.toLong(), sent)
            assertTrue(d.files["/data/local/tmp/a.apk"].contentEquals(data))
            // The connection goes on after it.
            assertTrue(adb.shell("true").ok)
            val e = assertThrows(java.io.IOException::class.java) { adb.push(data.inputStream(), data.size.toLong(), "/full/a.apk") }
            assertTrue(e.message!!, e.message!!.contains("no space"))
        }
    }

    @Test fun cancelInTheDialog() = Daemon(Owner.Cancels).use { d ->
        assertThrows(LocalAdb.NotAuthorized::class.java) { connect(d) }.let { }
    }

    @Test fun nobodyAnswers() = Daemon(Owner.IsAway).use { d ->
        assertThrows(LocalAdb.NotAuthorized::class.java) { connect(d, confirmMs = 300) }.let { }
    }

    @Test fun tlsOnlyNeedsPairing() = Daemon(tls = true).use { d ->
        assertThrows(LocalAdb.NeedsPairing::class.java) { connect(d) }.let { }
    }

    @Test fun debuggingOff() {
        val port = ServerSocket(0).use { it.localPort }
        assertThrows(LocalAdb.NotListening::class.java) { LocalAdb.connect(key, "MOMOTV", port = port) }
    }

    @Test fun keySurvivesSaving() {
        val again = AdbKey.load(key.save())
        assertNotNull(again)
        assertEquals(key.publicLine("a"), again!!.publicLine("a"))
        val token = MessageDigest.getInstance("SHA-1").digest(byteArrayOf(1))
        assertTrue(key.sign(token).contentEquals(again.sign(token)))
        assertNull(AdbKey.load("not a key"))
        assertNull(AdbKey.load(""))
    }

    @Test fun base64AsJavaDoes() = (0..64).forEach { n ->
        val data = ByteArray(n) { (it * 37 - 5).toByte() }
        assertEquals(Base64.getEncoder().encodeToString(data), AdbKey.base64(data))
    }
}
