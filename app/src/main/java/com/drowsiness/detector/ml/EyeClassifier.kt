package com.drowsiness.detector.ml

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * TFLite wrapper for the Eye Drowsiness CNN model.
 *
 * Model architecture (from train_cnn.py):
 *   Input:  (1, 32, 32, 1) - grayscale, normalized [0, 1]
 *   Output: (1, 2) - [non_drowsy_prob, drowsy_prob]
 *
 * Returns drowsy probability (output[0][1]).
 */
class EyeClassifier(context: Context) {

    private val interpreter: Interpreter
    private val inputBuffer: ByteBuffer
    private val outputArray: Array<FloatArray>

    companion object {
        private const val MODEL_FILE = "eye_cnn.tflite"
        private const val IMG_SIZE = 32
        private const val NUM_CLASSES = 2
        private const val FLOAT_SIZE = 4
    }

    init {
        val model = loadModelFile(context, MODEL_FILE)
        val options = Interpreter.Options().apply {
            setNumThreads(2)
        }
        interpreter = Interpreter(model, options)

        // Pre-allocate input buffer: 1 * 32 * 32 * 1 * 4 bytes
        inputBuffer = ByteBuffer.allocateDirect(1 * IMG_SIZE * IMG_SIZE * 1 * FLOAT_SIZE)
        inputBuffer.order(ByteOrder.nativeOrder())

        // Pre-allocate output: (1, 2)
        outputArray = Array(1) { FloatArray(NUM_CLASSES) }
    }

    /**
     * Predict drowsiness probability from a face/eye crop bitmap.
     * @param bitmap The eye region crop (any size, will be resized)
     * @return Drowsy probability [0.0, 1.0]
     */
    fun predict(bitmap: Bitmap): Float {
        // Resize to 32x32
        val resized = Bitmap.createScaledBitmap(bitmap, IMG_SIZE, IMG_SIZE, true)

        // Convert to grayscale normalized float buffer
        inputBuffer.rewind()
        val pixels = IntArray(IMG_SIZE * IMG_SIZE)
        resized.getPixels(pixels, 0, IMG_SIZE, 0, 0, IMG_SIZE, IMG_SIZE)

        for (pixel in pixels) {
            // Convert to grayscale: 0.299R + 0.587G + 0.114B
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val gray = (0.299f * r + 0.587f * g + 0.114f * b) / 255.0f
            inputBuffer.putFloat(gray)
        }

        // Run inference
        interpreter.run(inputBuffer, outputArray)

        // Return drowsy probability (index 1)
        return outputArray[0][1]
    }

    fun close() {
        interpreter.close()
    }

    private fun loadModelFile(context: Context, filename: String): MappedByteBuffer {
        val assetFileDescriptor = context.assets.openFd(filename)
        val fileInputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = fileInputStream.channel
        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            assetFileDescriptor.startOffset,
            assetFileDescriptor.declaredLength
        )
    }
}
