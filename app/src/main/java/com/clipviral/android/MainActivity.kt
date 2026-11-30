
package com.clipviral.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaMetadataRetriever

class MainActivity : Activity() {

    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(16, 19, 29))
        }

        val title = TextView(this).apply {
            text = "ClipViral"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Long Video Mode"
            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        val button = Button(this).apply {
            text = "Select Long Video"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                intent.type = "video/*"
                intent.addCategory(Intent.CATEGORY_OPENABLE)
                startActivityForResult(intent, 100)
            }
        }

        info = TextView(this).apply {
            text = "No video selected"
            textSize = 16f
            setTextColor(Color.WHITE)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(button)
        layout.addView(info)

        setContentView(layout)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK) {
            val uri: Uri? = data?.data

            if (uri != null) {
                showVideoInfo(uri)
            }
        }
    }

    private fun showVideoInfo(uri: Uri) {
        try {
            var name = "Unknown"
            var size = "Unknown"

            contentResolver.query(uri, null, null, null, null)?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)

                    if (nameIndex >= 0) {
                        name = it.getString(nameIndex) ?: "Unknown"
                    }

                    if (sizeIndex >= 0) {
                        val bytes = it.getLong(sizeIndex)
                        if (bytes >= 0) {
                            size = String.format("%.2f GB",
                                bytes / (1024.0 * 1024.0 * 1024.0))
                        }
                    }
                }
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(this, uri)

                val duration = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L

                val seconds = duration / 1000
                val minutes = seconds / 60

                info.text = """
                    VIDEO SELECTED!

                    Name: $name

                    Size: $size

                    Duration: ${minutes}m ${seconds % 60}s
                """.trimIndent()

            } finally {
                retriever.release()
            }

        } catch (e: Exception) {
            info.text = "Video reading error: ${e.message}"
        }
    }
}
