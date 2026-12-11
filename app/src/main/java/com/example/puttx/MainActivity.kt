package com.example.puttx

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var etKeyPath: EditText
    private lateinit var etSessionName: EditText
    private lateinit var rgConnectionType: RadioGroup
    private lateinit var lvSavedSessions: ListView
    private lateinit var sessionAdapter: ArrayAdapter<String>
    private val sessionList = mutableListOf<String>()

    private val pickKeyLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            val copiedPath = copyUriToCache(it)
            if (copiedPath != null) {
                etKeyPath.setText(copiedPath)
            } else {
                Toast.makeText(this, "Gagal membaca file key", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etHost = findViewById(R.id.etHost)
        etPort = findViewById(R.id.etPort)
        etKeyPath = findViewById(R.id.etKeyPath)
        etSessionName = findViewById(R.id.etSessionName)
        rgConnectionType = findViewById(R.id.rgConnectionType)
        lvSavedSessions = findViewById(R.id.lvSavedSessions)

        rgConnectionType.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbSsh -> etPort.setText("22")
                R.id.rbTelnet -> etPort.setText("23")
                R.id.rbRaw -> etPort.setText("80")
            }
        }

        findViewById<Button>(R.id.btnPickKey).setOnClickListener {
            pickKeyLauncher.launch("*/*")
        }

        val categories = listOf(
            "Session", "  Logging", "Terminal", "  Keyboard",
            "  Bell", "Window", "  Appearance", "  Colours",
            "Connection", "  Data", "  SSH", "  Telnet", "  Raw"
        )
        val lvCategories = findViewById<ListView>(R.id.lvCategories)
        lvCategories.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, categories)

        sessionAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, sessionList)
        lvSavedSessions.adapter = sessionAdapter
        refreshSessions()

        lvSavedSessions.setOnItemClickListener { _, _, position, _ ->
            etSessionName.setText(sessionList[position])
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            val name = etSessionName.text.toString().trim()
            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().trim().ifEmpty { "22" }
            val type = getSelectedConnectionType()
            val keyPath = etKeyPath.text.toString().trim()

            if (name.isEmpty() || host.isEmpty()) {
                Toast.makeText(this, "Isi nama sesi & Host Name!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val prefs = getSharedPreferences("puttx_sessions", Context.MODE_PRIVATE)
            prefs.edit().putString(name, "$host|$port|$type|$keyPath").apply()
            refreshSessions()
            Toast.makeText(this, "Session '$name' saved", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnLoad).setOnClickListener {
            val name = etSessionName.text.toString().trim()
            val prefs = getSharedPreferences("puttx_sessions", Context.MODE_PRIVATE)
            val data = prefs.getString(name, null)
            if (data != null) {
                val parts = data.split("|")
                etHost.setText(parts.getOrElse(0) { "" })
                etPort.setText(parts.getOrElse(1) { "22" })
                val type = parts.getOrElse(2) { "SSH" }
                etKeyPath.setText(parts.getOrElse(3) { "" })

                when (type) {
                    "Telnet" -> findViewById<RadioButton>(R.id.rbTelnet).isChecked = true
                    "Raw" -> findViewById<RadioButton>(R.id.rbRaw).isChecked = true
                    else -> findViewById<RadioButton>(R.id.rbSsh).isChecked = true
                }
            } else {
                Toast.makeText(this, "Sesi tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            val name = etSessionName.text.toString().trim()
            val prefs = getSharedPreferences("puttx_sessions", Context.MODE_PRIVATE)
            prefs.edit().remove(name).apply()
            etSessionName.text.clear()
            refreshSessions()
        }

        findViewById<Button>(R.id.btnOpen).setOnClickListener {
            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().trim().toIntOrNull() ?: 22
            val type = getSelectedConnectionType()
            val keyPath = etKeyPath.text.toString().trim()

            if (host.isEmpty()) {
                Toast.makeText(this, "Masukkan Host Name / IP!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val intent = Intent(this, TerminalActivity::class.java).apply {
                putExtra("HOST", host)
                putExtra("PORT", port)
                putExtra("TYPE", type)
                putExtra("KEY_PATH", keyPath)
            }
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnCancel).setOnClickListener { finish() }
    }

    private fun getSelectedConnectionType(): String = when (rgConnectionType.checkedRadioButtonId) {
        R.id.rbTelnet -> "Telnet"
        R.id.rbRaw -> "Raw"
        else -> "SSH"
    }

    private fun copyUriToCache(uri: Uri): String? {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return null
            val outFile = File(cacheDir, "puttx_key_${System.currentTimeMillis()}.key")
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
            input.close()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun refreshSessions() {
        val prefs = getSharedPreferences("puttx_sessions", Context.MODE_PRIVATE)
        sessionList.clear()
        sessionList.addAll(prefs.all.keys.sorted())
        sessionAdapter.notifyDataSetChanged()
    }
}
