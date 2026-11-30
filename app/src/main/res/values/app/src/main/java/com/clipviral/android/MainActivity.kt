package com.clipviral.android

import android.app.Activity
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var infoText: TextView

    private val videoPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                showVideoInfo(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
            setBackgroundColor(android.graphics.Color.rgb(16, 19, 29))
        }

        val title = TextView(this).apply {
            text = "ClipViral"
            textSize = 32f
            setTextColor(android.graphics.Color.WHITE)
        }

        val subtitle = TextView(this).apply {
            text = "Long Video Mode"
            textSize = 18f
            setTextColor(android.graphics.Color.LTGRAY)
        }

        val selectButton = Button(this).apply {
            text = "Select Long Video"
            setOnClickListener {
                videoPicker.launch(arrayOf("video/*"))
            }
        }

        infoText = TextView(this).apply {
            text = "Select a video to view its details."
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(selectButton)
        layout.addView(infoText)

        setContentView(layout)
    }

    private fun showVideoInfo(uri: Uri) {
        infoText.text = "Reading video information..."

        try {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }

            var fileName = "Unknown"
            var fileSize = "Unknown"

            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex =
                        cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)

                    val sizeIndex =
                        cursor.getColumnIndex(OpenableColumns.SIZE)

                    if (nameIndex >= 0) {
                        fileName = cursor.getString(nameIndex) ?: "Unknown"
                    }

                    if (sizeIndex >= 0) {
                        val bytes = cursor.getLong(sizeIndex)
                        if (bytes >= 0) {
                            fileSize = String.format(
                                Locale.US,
                                "%.2f GB",
                                bytes / (1024.0 * 1024.0 * 1024.0)
                            )
                        }
                    }
                }
            }

            val retriever = MediaMetadataRetriever()

            try {
                retriever.setDataSource(this, uri)

                val durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L

                val totalSeconds = durationMs / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60

                infoText.text = """
                    Video Selected Successfully!

                    Name: $fileName

                    Size: $fileSize

                    Duration: ${minutes}m ${seconds}s

                    Ready for the next step.
                """.trimIndent()

            } finally {
                retriever.release()
            }

        } catch (e: Exception) {
            infoText.text = "Could not read video: ${e.message}"
        }
    }
}
