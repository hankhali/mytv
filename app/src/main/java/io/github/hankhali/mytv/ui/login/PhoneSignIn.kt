package io.github.hankhali.mytv.ui.login

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom

/** What the phone sent. Empty strings mean "not filled in". */
data class PhoneLogin(val server: String, val username: String, val password: String, val name: String)

/**
 * A tiny web page on the home network, so the login can be typed on a phone instead of with the remote.
 *
 * The page lives at a random path ([address]) that only someone who can see the TV screen knows, and it
 * stops as soon as the sign-in screen closes. Nothing is stored here: what the phone sends goes straight
 * into the normal sign-in, which encrypts it like a login typed with the remote.
 */
class PhoneSignIn private constructor(private val socket: ServerSocket, host: String) {
    private val token = randomToken()

    /** What to type on the phone, e.g. 192.168.1.20:8686/k3x9qa (phones add http:// themselves). */
    val address: String = "$host:${socket.localPort}/$token"

    @Volatile private var closed = false

    /** Answers phones until [close]. Blocks, so call it from a background thread. */
    fun serve(onLogin: (PhoneLogin) -> Unit) {
        while (!closed) {
            val client = try {
                socket.accept()
            } catch (_: Exception) {
                break
            }
            client.use { runCatching { answer(it, onLogin) } }
        }
    }

    fun close() {
        closed = true
        runCatching { socket.close() }
    }

    private fun answer(client: Socket, onLogin: (PhoneLogin) -> Unit) {
        client.soTimeout = 15_000
        val input = BufferedInputStream(client.getInputStream())
        val requestLine = readLine(input) ?: return
        var contentLength = 0
        while (true) {
            val header = readLine(input) ?: return
            if (header.isEmpty()) break
            val colon = header.indexOf(':')
            if (colon > 0 && header.substring(0, colon).trim().equals("Content-Length", ignoreCase = true)) {
                contentLength = header.substring(colon + 1).trim().toIntOrNull() ?: 0
            }
        }
        val parts = requestLine.split(' ')
        val method = parts.getOrNull(0).orEmpty()
        val path = parts.getOrNull(1).orEmpty().substringBefore('?')
        val out = client.getOutputStream()

        fun reply(status: String, html: String) {
            val body = html.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
            out.write(head.toByteArray(Charsets.US_ASCII))
            out.write(body)
            out.flush()
        }

        if (path.trimEnd('/') != "/$token") {
            reply("404 Not Found", page("Not found", "<p>Type the address exactly as it shows on your TV.</p>"))
            return
        }
        when (method) {
            "GET" -> reply("200 OK", FORM)
            "POST" -> {
                if (contentLength !in 1..MAX_BODY) {
                    reply("400 Bad Request", page("Something went wrong", "<p>Go back and try again.</p>"))
                    return
                }
                val fields = parseForm(String(readBytes(input, contentLength), Charsets.UTF_8))
                val login = PhoneLogin(
                    server = fields["server"].orEmpty().trim(),
                    username = fields["username"].orEmpty().trim(),
                    password = fields["password"].orEmpty().trim(),
                    name = fields["name"].orEmpty().trim(),
                )
                if (login.server.isEmpty()) {
                    reply("200 OK", page("Server address missing", "<p>Go back and fill in the server address.</p>"))
                    return
                }
                onLogin(login)
                reply(
                    "200 OK",
                    page(
                        "Sent to your TV",
                        "<p>Look at your TV now. It is checking your login with your provider.</p>" +
                            "<p>If the TV says something is wrong, go back, fix it and press Send to TV again.</p>",
                    ),
                )
            }
            else -> reply("405 Method Not Allowed", page("Not allowed", ""))
        }
    }

    companion object {
        private const val MAX_BODY = 8 * 1024
        private val PORTS = listOf(8686, 8687, 8688, 8689)

        /** Starts the page, or returns null when the TV box isn't on a home network (no Wi-Fi or cable). */
        fun start(): PhoneSignIn? {
            val host = localAddress() ?: return null
            for (port in PORTS) {
                val socket = runCatching { ServerSocket(port) }.getOrNull() ?: continue
                return PhoneSignIn(socket, host)
            }
            return null
        }

        /** The box's address on the home network, preferring Wi-Fi and cable over anything else. */
        private fun localAddress(): String? {
            val candidates = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it } }
                .filter { (_, ip) -> ip.isSiteLocalAddress }
            val preferred = candidates.firstOrNull { (name, _) -> name.startsWith("wlan") || name.startsWith("eth") }
            return (preferred ?: candidates.firstOrNull())?.second?.hostAddress
        }

        /** Six characters that are hard to mix up when typed on a phone (no 0/o, 1/l/i). */
        private fun randomToken(): String {
            val letters = "abcdefghjkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            return (1..6).map { letters[random.nextInt(letters.length)] }.joinToString("")
        }

        private fun readLine(input: InputStream): String? {
            val buffer = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b == -1) return if (buffer.size() == 0) null else buffer.toString("US-ASCII")
                if (b == '\n'.code) return buffer.toString("US-ASCII").trimEnd('\r')
                if (buffer.size() > 4096) return null
                buffer.write(b)
            }
        }

        private fun readBytes(input: InputStream, count: Int): ByteArray {
            val bytes = ByteArray(count)
            var read = 0
            while (read < count) {
                val n = input.read(bytes, read, count - read)
                if (n == -1) break
                read += n
            }
            return bytes.copyOf(read)
        }

        internal fun parseForm(body: String): Map<String, String> =
            body.split('&').filter { it.isNotEmpty() }.associate { pair ->
                val key = pair.substringBefore('=')
                val value = pair.substringAfter('=', "")
                URLDecoder.decode(key, "UTF-8") to URLDecoder.decode(value, "UTF-8")
            }

        private fun page(title: String, body: String) = """
            <!DOCTYPE html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>mytv</title><style>$STYLE</style></head>
            <body><main><h1>$title</h1>$body</main></body></html>
        """.trimIndent()

        private const val STYLE = """
            body{margin:0;background:#0B0E14;color:#F4F6FA;font:17px/1.45 system-ui,-apple-system,sans-serif}
            main{max-width:440px;margin:0 auto;padding:28px 20px}
            h1{font-size:24px;margin:0 0 8px}
            p{color:#A9B1BF;margin:0 0 18px}
            label{display:block;font-weight:600;margin:18px 0 6px}
            small{display:block;color:#717B8C;margin-top:4px}
            input{box-sizing:border-box;width:100%;padding:14px;font-size:17px;border-radius:10px;
              border:1px solid #2E3644;background:#151A23;color:#F4F6FA}
            input:focus{outline:2px solid #FF6B4A;border-color:transparent}
            button{margin-top:26px;width:100%;padding:16px;font-size:18px;font-weight:700;border:0;
              border-radius:12px;background:#FF6B4A;color:#1A0A05}
            .row{display:flex;gap:8px}.row input{flex:1}
            .row button{width:auto;margin:0;padding:0 14px;font-size:15px;background:#1F2632;color:#F4F6FA}
        """

        private val FORM = page(
            "Sign in to mytv",
            """
            <p>Type the details your TV provider sent you. Capital and small letters must match exactly.</p>
            <form method="post" autocomplete="off">
              <label for="server">Server address</label>
              <input id="server" name="server" required autocapitalize="none" autocorrect="off" spellcheck="false"
                inputmode="url" placeholder="tv.myprovider.com:8080">
              <small>You can also paste the full link your provider sent.</small>
              <label for="username">Username</label>
              <input id="username" name="username" autocapitalize="none" autocorrect="off" spellcheck="false">
              <label for="password">Password</label>
              <div class="row">
                <input id="password" name="password" type="password" autocapitalize="none" autocorrect="off" spellcheck="false">
                <button type="button" onclick="var p=document.getElementById('password');p.type=p.type==='password'?'text':'password';this.textContent=p.type==='password'?'Show':'Hide'">Show</button>
              </div>
              <label for="name">Name for this login <span style="font-weight:400;color:#717B8C">(optional)</span></label>
              <input id="name" name="name" placeholder="Living room">
              <button type="submit">Send to TV</button>
            </form>
            """.trimIndent(),
        )
    }
}
