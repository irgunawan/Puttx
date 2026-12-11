package com.example.puttx

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

class TerminalActivity : AppCompatActivity() {

    private lateinit var tvOutput: TextView
    private lateinit var svTerminal: ScrollView
    private lateinit var etCommand: EditText

    private var connectionType: String = "SSH"
    private var sshSession: Session? = null
    private var sshChannel: ChannelShell? = null
    private var rawSocket: Socket? = null
    private var outputStream: OutputStream? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_terminal)

        val host = intent.getStringExtra("HOST") ?: ""
        val port = intent.getIntExtra("PORT", 22)
        connectionType = intent.getStringExtra("TYPE") ?: "SSH"
        val keyPath = intent.getStringExtra("KEY_PATH") ?: ""

        findViewById<TextView>(R.id.tvTerminalTitle).text = "$host ($connectionType) - Puttx"
        tvOutput = findViewById(R.id.tvTerminalOutput)
        svTerminal = findViewById(R.id.svTerminal)
        etCommand = findViewById(R.id.etCommandInput)

        findViewById<Button>(R.id.btnCloseTerminal).setOnClickListener {
            disconnect()
            finish()
        }

        findViewById<Button>(R.id.btnSend).setOnClickListener { sendCommand() }

        findViewById<Button>(R.id.btnCtrlC).setOnClickListener {
            sendRawBytes(byteArrayOf(3))
        }

        etCommand.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCommand()
                true
            } else false
        }

        when (connectionType) {
            "SSH" -> promptSshCredentials(host, port, keyPath)
            "Telnet" -> {
                appendText("Connecting via Telnet to $host:$port...\n")
                connectSocket(host, port, isTelnet = true)
            }
            else -> {
                appendText("Connecting via Raw Socket to $host:$port...\n")
                connectSocket(host, port, isTelnet = false)
            }
        }
    }

    private fun promptSshCredentials(host: String, port: Int, keyPath: String) {
        val hasKey = keyPath.isNotEmpty() && File(keyPath).exists()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etUser = EditText(this).apply { hint = "login as: (username)" }
        val etSecret = EditText(this).apply {
            hint = if (hasKey) "Key Passphrase (kosongkan jika tanpa passphrase)" else "Password"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(etUser)
        layout.addView(etSecret)

        if (hasKey) {
            val tvKeyInfo = TextView(this).apply {
                text = "Key: ${File(keyPath).name}"
                textSize = 11f
                setPadding(0, 12, 0, 0)
            }
            layout.addView(tvKeyInfo)
        }

        AlertDialog.Builder(this)
            .setTitle("Puttx SSH Login")
            .setView(layout)
            .setCancelable(false)
            .setPositiveButton("Login") { _, _ ->
                val user = etUser.text.toString().trim()
                val secret = etSecret.text.toString()
                appendText("login as: $user\n")
                connectSsh(host, port, user, secret, if (hasKey) keyPath else null)
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .show()
    }

    private fun connectSsh(
        host: String,
        port: Int,
        user: String,
        secret: String,
        keyPath: String?
    ) {
        thread {
            try {
                val jsch = JSch()
                if (!keyPath.isNullOrEmpty()) {
                    if (secret.isNotEmpty()) {
                        jsch.addIdentity(keyPath, secret)
                    } else {
                        jsch.addIdentity(keyPath)
                    }
                }

                sshSession = jsch.getSession(user, host, port).apply {
                    if (keyPath.isNullOrEmpty()) {
                        setPassword(secret)
                    }
                    setConfig("StrictHostKeyChecking", "no")
                    connect(10000)
                }

                sshChannel = (sshSession?.openChannel("shell") as ChannelShell).apply {
                    setPtyType("dumb")
                    outputStream = this.outputStream
                    val inputStream: InputStream = this.inputStream
                    connect()

                    val buffer = ByteArray(1024)
                    var bytesRead: Int
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        appendText(String(buffer, 0, bytesRead))
                    }
                }
            } catch (e: Exception) {
                appendText("\n[Puttx SSH Error]: ${e.message}\n")
            }
        }
    }

    private fun connectSocket(host: String, port: Int, isTelnet: Boolean) {
        thread {
            try {
                val socket = Socket().apply {
                    connect(InetSocketAddress(host, port), 10000)
                }
                rawSocket = socket
                outputStream = socket.getOutputStream()
                val input = socket.getInputStream()

                val buffer = ByteArray(1024)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    if (isTelnet) {
                        val cleaned = parseTelnetBytes(buffer, bytesRead, outputStream)
                        if (cleaned.isNotEmpty()) {
                            appendText(cleaned)
                        }
                    } else {
                        appendText(String(buffer, 0, bytesRead))
                    }
                }
                appendText("\n[Connection closed by remote host]\n")
            } catch (e: Exception) {
                appendText("\n[Puttx ${if (isTelnet) "Telnet" else "Raw"} Error]: ${e.message}\n")
            }
        }
    }

    private fun parseTelnetBytes(buffer: ByteArray, length: Int, out: OutputStream?): String {
        val iac: Byte = 255.toByte()
        val will: Byte = 251.toByte()
        val wont: Byte = 252.toByte()
        val doCmd: Byte = 253.toByte()
        val dont: Byte = 254.toByte()

        val displayBuffer = ByteArrayOutputStream()
        var i = 0
        while (i < length) {
            val b = buffer[i]
            if (b == iac && i + 2 < length) {
                val cmd = buffer[i + 1]
                val opt = buffer[i + 2]
                when (cmd) {
                    doCmd -> out?.write(byteArrayOf(iac, wont, opt))
                    will -> out?.write(byteArrayOf(iac, dont, opt))
                }
                out?.flush()
                i += 3
            } else {
                displayBuffer.write(b.toInt())
                i++
            }
        }
        return displayBuffer.toString("UTF-8")
    }

    private fun sendCommand() {
        val lineEnding = if (connectionType == "Telnet") "\r\n" else "\n"
        val cmd = etCommand.text.toString() + lineEnding
        etCommand.text.clear()
        if (connectionType != "SSH") {
            appendText(cmd)
        }
        sendRawBytes(cmd.toByteArray())
    }

    private fun sendRawBytes(bytes: ByteArray) {
        thread {
            try {
                outputStream?.write(bytes)
                outputStream?.flush()
            } catch (e: Exception) {
                appendText("\n[Send Error]: ${e.message}\n")
            }
        }
    }

    private fun appendText(text: String) {
        runOnUiThread {
            tvOutput.append(text)
            svTerminal.post { svTerminal.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun disconnect() {
        thread {
            try {
                sshChannel?.disconnect()
                sshSession?.disconnect()
                rawSocket?.close()
            } catch (_: Exception) {
            }
        }
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}
