package com.deeprecover.app

import androidx.activity.ComponentActivity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream

data class VideoHit(
    val name: String,
    val uri: Uri,
    val size: Long,
    val modified: Long,
    val format: String,
    val integrity: String
)

class MainActivity : ComponentActivity() {
    private val hits = mutableListOf<VideoHit>()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private var pendingExport: VideoHit? = null

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            scanFolder(uri)
        }
    }

    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { target ->
        val hit = pendingExport
        if (target != null && hit != null) exportVideo(hit, target)
        pendingExport = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF080D16.toInt()
        window.navigationBarColor = 0xFF080D16.toInt()
        buildUi()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply { setBackgroundColor(0xFF080D16.toInt()) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)

        label("DEEPRECOVER", 13, 0xFF55D6BE.toInt(), true)
        label("Video recovery &\nfile analysis", 30, 0xFFF4F7FB.toInt(), true)
        label("Scan folders you can access. Check video signatures, inspect files and export safe copies.", 14, 0xFF9AA8BA.toInt())
        status = label("No folder selected", 14, 0xFFFFD18A.toInt())
        button("Choose folder to scan") { folderPicker.launch(null) }
        button("Scan again") { status.text = "Choose a folder first"; folderPicker.launch(null) }
        label("SCAN RESULTS", 12, 0xFF55D6BE.toInt(), true)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(results)
        label("Important limitation", 16, 0xFFF4F7FB.toInt(), true)
        label("Android encrypts internal storage. After a factory reset, the old encryption keys are normally destroyed. This app cannot scan raw deleted sectors or bypass encryption. It scans only folders you grant access to; a file signature does not guarantee that a video is complete or playable.", 13, 0xFF9AA8BA.toInt())
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false): TextView {
        val v = TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(v)
        return v
    }

    private fun button(text: String, action: () -> Unit) {
        val b = Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(0xFF071018.toInt())
            setBackgroundColor(0xFF55D6BE.toInt())
            setOnClickListener { action() }
        }
        val p = LinearLayout.LayoutParams(-1, dp(52))
        p.setMargins(0, dp(7), 0, dp(9))
        root.addView(b, p)
    }

    private fun scanFolder(uri: Uri) {
        hits.clear()
        results.removeAllViews()
        status.text = "Scanning selected folder…"
        val folder = DocumentFile.fromTreeUri(this, uri)
        if (folder == null || !folder.isDirectory) {
            status.text = "Could not open this folder"
            return
        }
        walk(folder, 0)
        hits.sortByDescending { it.modified }
        status.text = "Found ${hits.size} video file(s) in accessible folders"
        if (hits.isEmpty()) addResultText("No supported video files found in this folder.")
        hits.take(500).forEach { addHit(it) }
        if (hits.size > 500) addResultText("Showing first 500 results. The scan found ${hits.size} files.")
    }

    private fun walk(folder: DocumentFile, depth: Int) {
        if (depth > 20 || hits.size >= 5000) return
        for (file in folder.listFiles()) {
            if (file.isDirectory) walk(file, depth + 1)
            else if (file.isFile && isVideo(file.name.orEmpty(), file.type)) {
                val (format, integrity) = inspect(file.uri)
                hits.add(VideoHit(file.name ?: "Unnamed video", file.uri, file.length(), file.lastModified(), format, integrity))
            }
            if (hits.size >= 5000) return
        }
    }

    private fun isVideo(name: String, mime: String?): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("mp4", "m4v", "mov", "3gp", "mkv", "avi", "webm", "ts", "mts", "m2ts", "mpg", "mpeg", "wmv", "flv") ||
            (mime?.startsWith("video/") == true)
    }

    private fun inspect(uri: Uri): Pair<String, String> {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return "Unknown" to "Unreadable"
            val bytes = BufferedInputStream(input).use { stream -> ByteArray(16).also { stream.read(it) } }
            when {
                bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" -> "MP4 / MOV" to "Container header found"
                bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte() -> "Matroska / WebM" to "EBML header found"
                bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" -> "AVI / RIFF" to "RIFF header found"
                bytes.size >= 4 && bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0x01.toByte() -> "MPEG" to "MPEG start code found"
                else -> "Video / unknown" to "Header not recognised"
            }
        } catch (_: Exception) {
            "Unknown" to "Could not read header"
        }
    }

    private fun addHit(hit: VideoHit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(0xFF121C2A.toInt())
        }
        val title = TextView(this).apply {
            text = hit.name
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFF4F7FB.toInt())
        }
        val info = TextView(this).apply {
            text = "${hit.format}  •  ${formatSize(hit.size)}\n${hit.integrity}\nHeader check only — playback not verified"
            textSize = 12f
            setTextColor(0xFF9AA8BA.toInt())
            setPadding(0, dp(5), 0, dp(5))
        }
        val export = Button(this).apply {
            text = "Export a copy"
            isAllCaps = false
            setOnClickListener {
                pendingExport = hit
                exportPicker.launch(hit.name.substringAfterLast('/'))
            }
        }
        card.addView(title); card.addView(info); card.addView(export)
        val params = LinearLayout.LayoutParams(-1, -2)
        params.setMargins(0, dp(5), 0, dp(7))
        results.addView(card, params)
    }

    private fun addResultText(text: String) {
        val v = TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(0xFF9AA8BA.toInt())
            setPadding(0, dp(12), 0, dp(12))
        }
        results.addView(v)
    }

    private fun exportVideo(hit: VideoHit, target: Uri) {
        try {
            val input = contentResolver.openInputStream(hit.uri) ?: error("Source cannot be opened")
            val output = contentResolver.openOutputStream(target) ?: error("Destination cannot be opened")
            input.use { source -> output.use { destination -> source.copyTo(destination) } }
            Toast.makeText(this, "Copy exported", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024L * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "${bytes} B"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
