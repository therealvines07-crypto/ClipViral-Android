
package com.clipviral.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Bitmap
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaMetadataRetriever
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaCodec
import java.nio.ByteBuffer
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var scanButton: Button
    private var selectedUri: Uri? = null

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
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

        val selectButton = Button(this).apply {
            text = "Select Long Video"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                intent.type = "video/*"
                intent.addCategory(Intent.CATEGORY_OPENABLE)
                startActivityForResult(intent, 100)
            }
        }

        scanButton = Button(this).apply {
            text = "Scan Video"
            isEnabled = false
            setOnClickListener {
                selectedUri?.let { scanVideo(it) }
            }
        }

        info = TextView(this).apply {
            text = "No video selected"
            textSize = 16f
            setTextColor(Color.WHITE)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(selectButton)
        layout.addView(scanButton)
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
            val uri = data?.data ?: return

            try {
                data.flags.let {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        it and Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            } catch (_: Exception) {
            }

            selectedUri = uri
            showVideoInfo(uri)
            scanButton.isEnabled = true
        }
    }

    private fun showVideoInfo(uri: Uri) {
        try {
            var name = "Unknown"
            var size = "Unknown"

            contentResolver.query(uri, null, null, null, null)?.use {
                if (it.moveToFirst()) {
                    val n = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = it.getColumnIndex(OpenableColumns.SIZE)

                    if (n >= 0) name = it.getString(n) ?: "Unknown"

                    if (s >= 0) {
                        val bytes = it.getLong(s)
                        if (bytes >= 0) {
                            size = String.format(
                                "%.2f GB",
                                bytes / (1024.0 * 1024.0 * 1024.0)
                            )
                        }
                    }
                }
            }

            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)

            val duration = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L

            retriever.release()

            info.text = """
                VIDEO SELECTED!

                Name: $name
                Size: $size
                Duration: ${duration / 60000}m ${(duration / 1000) % 60}s

                Ready to scan.
            """.trimIndent()

        } catch (e: Exception) {
            info.text = "Video reading error: ${e.message}"
        }
    }

    private fun scanVideo(uri: Uri) {
        scanButton.isEnabled = false
        info.text = "Scanning video...\nPlease wait."

        executor.execute {
            val extractor = MediaExtractor()

            try {
                extractor.setDataSource(this, uri, null)

                val videoTracks = mutableSetOf<Int>()
                val chunks = mutableMapOf<Long, IntArray>()

                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: ""

                    extractor.selectTrack(i)

                    if (mime.startsWith("video/")) {
                        videoTracks.add(i)
                    }
                }

                var totalSamples = 0L
                var totalKeyframes = 0L
                 extractor.seekTo(0L,
                 MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                while (extractor.sampleTime >= 0) {
                    val timeUs = extractor.sampleTime
                    val track = extractor.sampleTrackIndex
                    val chunk = timeUs / 300_000_000L

                    val stats = chunks.getOrPut(chunk) {
                        intArrayOf(0, 0)
                    }

                    stats[0]++

                    if (
                        videoTracks.contains(track) &&
                        (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    ) {
                        stats[1]++
                        totalKeyframes++
                    }

                    totalSamples++

                    if (totalSamples % 5000L == 0L) {
                        val count = totalSamples
                        handler.post {
                            info.text = "Scanning video...\nSamples read: $count"
                        }
                    }

                    if (!extractor.advance()) break
                }

                val report = StringBuilder()
                report.append("SCAN COMPLETE!\n\n")
                val audioReport = analyzeAudio(uri)

                report.append(audioReport)
                report.append("\n\n")
                val visualReport = analyzeVisualChanges(uri)

                report.append(visualReport)
                report.append("\n\n")
                report.append("Total samples: $totalSamples\n")
                report.append("Video keyframes: $totalKeyframes\n")
                report.append("5-minute segments: ${chunks.size}\n\n")

                for ((index, stats) in chunks.toSortedMap()) {
                    val start = index * 5
                    report.append(
                        "${start}–${start + 5} min: " +
                        "${stats[0]} samples, ${stats[1]} keyframes\n"
                    )
                }

                handler.post {
                    info.text = report.toString()
                    scanButton.isEnabled = true
                }

            } catch (e: Exception) {
                handler.post {
                    info.text = "Scan error: ${e.message}"
                    scanButton.isEnabled = true
                }
            } finally {
                extractor.release()
            }
        }
    }
private fun analyzeAudio(uri: Uri): String {
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null

    try {
        extractor.setDataSource(this, uri, null)

        var audioTrack = -1
        var audioFormat: MediaFormat? = null

        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue

            if (mime.startsWith("audio/")) {
                audioTrack = i
                audioFormat = format
                break
            }
        }

        if (audioTrack < 0 || audioFormat == null) {
            return "No audio track found."
        }

        extractor.selectTrack(audioTrack)

        val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
        decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(audioFormat, null, null, 0)
        decoder.start()

        val scores = sortedMapOf<Long, Double>()
        val bufferInfo = MediaCodec.BufferInfo()

        var inputDone = false
        var outputDone = false

        while (!outputDone) {

            if (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(10000)

                if (inputIndex >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inputIndex)!!

                    val sampleSize = extractor.readSampleData(inputBuffer, 0)

                    if (sampleSize < 0) {
                        decoder.queueInputBuffer(
                            inputIndex, 0, 0, 0,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        inputDone = true
                    } else {
                        val time = extractor.sampleTime

                        decoder.queueInputBuffer(
                            inputIndex, 0, sampleSize, time, 0
                        )
                        extractor.advance()
                    }
                }
            }

            val outputIndex = decoder.dequeueOutputBuffer(
                bufferInfo, 10000
            )

            if (outputIndex >= 0) {
                val output = decoder.getOutputBuffer(outputIndex)

                if (output != null && bufferInfo.size > 0) {
                    output.position(bufferInfo.offset)
                    output.limit(bufferInfo.offset + bufferInfo.size)

                    val pcm = output.slice().order(
                        java.nio.ByteOrder.LITTLE_ENDIAN
                    )

                    var sum = 0.0
                    var count = 0

                    while (pcm.remaining() >= 2) {
                        val sample = pcm.short.toDouble() / 32768.0
                        sum += sample * sample
                        count++
                    }

                    if (count > 0) {
                        val rms = kotlin.math.sqrt(sum / count)
                        val second = bufferInfo.presentationTimeUs / 1000000L

                        scores[second] = maxOf(
                            scores[second] ?: 0.0,
                            rms
                        )
                    }
                }

                if (
                    bufferInfo.flags and
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                ) {
                    outputDone = true
                }

                decoder.releaseOutputBuffer(outputIndex, false)
            }
        }

        if (scores.isEmpty()) {
            return "Audio analysis: No samples found."
        }

        val highlights = mutableListOf<Map.Entry<Long, Double>>()

for (entry in scores.entries.sortedByDescending { it.value }) {
    if (highlights.none {
            kotlin.math.abs(it.key - entry.key) < 5L
        }) {
        highlights.add(entry)
    }

    if (highlights.size == 5) break
}

val highlightText = highlights
    .sortedBy { it.key }
    .mapIndexed { index, entry ->
        "${index + 1}. ${entry.key} seconds (intensity ${"%.3f".format(entry.value)})"
    }
    .joinToString("\n")

val loudest = scores.maxByOrNull { it.value }!!

return "Audio analysed: ${scores.size} seconds\n" +
        "Potential highlights:\n$highlightText\n\n" +
        "Loudest moment: ${loudest.key} seconds\n" +
        "Audio intensity: ${"%.3f".format(loudest.value)}"
    } catch (e: Exception) {
        return "Audio analysis error: ${e.message}"
    } finally {
        try {
            decoder?.stop()
        } catch (_: Exception) {}

        decoder?.release()
        extractor.release()
    }
}
    private fun analyzeVisualChanges(uri: Uri): String {
    val retriever = MediaMetadataRetriever()
    val changes = mutableListOf<Pair<Long, Double>>()

    try {
        retriever.setDataSource(this, uri)

        val durationMs = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_DURATION
        )?.toLongOrNull() ?: return "Video duration unavailable."

        var previousBitmap: Bitmap? = null

        for (second in 0L until durationMs / 1000L step 5L) {
            val frame = retriever.getFrameAtTime(
                second * 1_000_000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: continue

            val small = Bitmap.createScaledBitmap(frame, 32, 32, true)

            if (small !== frame) {
                frame.recycle()
            }

            val previous = previousBitmap

            if (previous != null) {
                var difference = 0.0
                var pixels = 0

                for (y in 0 until 32) {
                    for (x in 0 until 32) {
                        val a = previous.getPixel(x, y)
                        val b = small.getPixel(x, y)

                        difference += kotlin.math.abs(
                            Color.red(a) - Color.red(b)
                        )
                        difference += kotlin.math.abs(
                            Color.green(a) - Color.green(b)
                        )
                        difference += kotlin.math.abs(
                            Color.blue(a) - Color.blue(b)
                        )

                        pixels++
                    }
                }

                val score = difference / (pixels * 3.0)

                if (score >= 25.0) {
                    changes.add(Pair(second, score))
                }
            }

            previousBitmap?.recycle()
            previousBitmap = small
        }

        previousBitmap?.recycle()

        val results = changes
            .sortedByDescending { it.second }
            .distinctBy { it.first / 10 }
            .take(5)
            .sortedBy { it.first }

        if (results.isEmpty()) {
            return "No major visual changes detected."
        }

        val report = results.mapIndexed { index, item ->
            "${index + 1}. ${item.first} seconds (change ${"%.1f".format(item.second)})"
        }.joinToString("\n")

        return "Potential visual changes:\n$report"

    } catch (e: Exception) {
        return "Visual analysis error: ${e.message}"
    } finally {
        retriever.release()
    }
    }
    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
