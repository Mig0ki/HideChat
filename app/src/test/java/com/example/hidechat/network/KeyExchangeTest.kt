package com.example.hidechat.network

import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.io.PrintWriter
import java.security.SecureRandom

/**
 * Testy jednostkowe protokołu wymiany kluczy ECDH.
 *
 * Symulują hosta i klienta za pomocą PipedInputStream/PipedOutputStream.
 * Wymagają android.testOptions.unitTests.isReturnDefaultValues = true
 * (skonfigurowane w build.gradle.kts) aby android.util.Log nie rzucał wyjątków.
 */
class KeyExchangeTest {

    /** Tworzy parę (BufferedReader, PrintWriter) połączonych przez PipedStream. */
    private fun makePipe(): Pair<BufferedReader, PrintWriter> {
        val out = PipedOutputStream()
        val inp = PipedInputStream(out)
        return Pair(BufferedReader(InputStreamReader(inp)), PrintWriter(out, true))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Test 1: poprawne hasło – obie strony dostają identyczny groupKey
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `correct password - both sides receive identical groupKey`() {
        val roomId   = "room-abcdef-1234"
        val password = "SecretPass1"
        val groupKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        // Rury: klient→serwer i serwer→klient
        val (cToSReader, cToSWriter) = makePipe()
        val (sToCReader, sToCWriter) = makePipe()

        var serverOk    = false
        var clientKey: ByteArray? = null

        val serverThread = Thread {
            serverOk = KeyExchange.serverHandshake(
                reader   = cToSReader,
                writer   = sToCWriter,
                roomId   = roomId,
                password = password,
                groupKey = groupKey
            )
        }
        val clientThread = Thread {
            clientKey = KeyExchange.clientHandshake(
                reader   = sToCReader,
                writer   = cToSWriter,
                roomId   = roomId,
                password = password
            )
        }

        serverThread.start()
        clientThread.start()
        serverThread.join(10_000)
        clientThread.join(10_000)

        assertTrue("Handshake serwera powinien się udać", serverOk)
        assertNotNull("Klient powinien odebrać groupKey", clientKey)
        assertArrayEquals("groupKey po obu stronach musi być identyczny", groupKey, clientKey)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Test 2: złe hasło – handshake musi zakończyć się niepowodzeniem
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `wrong password - handshake fails on both sides`() {
        val roomId       = "room-secure-xyz"
        val serverPass   = "CorrectPassword1"
        val clientBadPass = "WrongPassword999"
        val groupKey     = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val (cToSReader, cToSWriter) = makePipe()
        val (sToCReader, sToCWriter) = makePipe()

        var serverOk    = true          // będzie false po nieudanym verify
        var clientKey: ByteArray? = ByteArray(1)  // będzie null po nieudanym verify

        val serverThread = Thread {
            serverOk = KeyExchange.serverHandshake(
                reader   = cToSReader,
                writer   = sToCWriter,
                roomId   = roomId,
                password = serverPass,
                groupKey = groupKey
            )
        }
        val clientThread = Thread {
            clientKey = KeyExchange.clientHandshake(
                reader   = sToCReader,
                writer   = cToSWriter,
                roomId   = roomId,
                password = clientBadPass
            )
        }

        serverThread.start()
        clientThread.start()

        // Klient wróci szybko (błędna weryfikacja sConfirm).
        clientThread.join(10_000)

        // Zamknij rurę klient→serwer, żeby serwer dostał EOF
        // zamiast czekać na ClientConfirm, który nigdy nie przyjdzie.
        cToSWriter.close()

        serverThread.join(10_000)

        assertNull("Klient NIE powinien odebrać groupKey przy złym haśle", clientKey)
        assertFalse("Serwer NIE powinien potwierdzić handshake przy złym haśle", serverOk)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Test 3: pokój bez hasła (anonimowe ECDH) – powinno działać
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `no password room - anonymous ECDH succeeds`() {
        val roomId   = "open-room-no-password"
        val groupKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val (cToSReader, cToSWriter) = makePipe()
        val (sToCReader, sToCWriter) = makePipe()

        var serverOk    = false
        var clientKey: ByteArray? = null

        val serverThread = Thread {
            serverOk = KeyExchange.serverHandshake(
                reader   = cToSReader,
                writer   = sToCWriter,
                roomId   = roomId,
                password = null,
                groupKey = groupKey
            )
        }
        val clientThread = Thread {
            clientKey = KeyExchange.clientHandshake(
                reader   = sToCReader,
                writer   = cToSWriter,
                roomId   = roomId,
                password = null
            )
        }

        serverThread.start()
        clientThread.start()
        serverThread.join(10_000)
        clientThread.join(10_000)

        assertTrue("Handshake bez hasła powinien się udać", serverOk)
        assertNotNull("Klient powinien odebrać groupKey bez hasła", clientKey)
        assertArrayEquals("groupKey musi być identyczny bez hasła", groupKey, clientKey)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Test 4: różne roomId (błędna sól) – handshake musi zakończyć się niepowodzeniem
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `mismatched roomId - handshake fails`() {
        val password = "SharedPassword1"
        val groupKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val (cToSReader, cToSWriter) = makePipe()
        val (sToCReader, sToCWriter) = makePipe()

        var serverOk    = true
        var clientKey: ByteArray? = ByteArray(1)

        val serverThread = Thread {
            serverOk = KeyExchange.serverHandshake(
                reader   = cToSReader,
                writer   = sToCWriter,
                roomId   = "room-original-id",
                password = password,
                groupKey = groupKey
            )
        }
        val clientThread = Thread {
            clientKey = KeyExchange.clientHandshake(
                reader   = sToCReader,
                writer   = cToSWriter,
                roomId   = "room-DIFFERENT-id",
                password = password
            )
        }

        serverThread.start()
        clientThread.start()
        clientThread.join(10_000)
        cToSWriter.close()
        serverThread.join(10_000)

        assertNull("Klient NIE powinien odebrać groupKey przy różnych roomId", clientKey)
        assertFalse("Serwer NIE powinien potwierdzić handshake przy różnych roomId", serverOk)
    }
}
