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
 * TFLite wrapper for the Mouth/Yawn CNN model.
 *
 * Model architecture (from train_mouth_cnn.py):
 *   Input:  (1, 32, 32, 1) - grayscale, normalized [0, 1]
 *   Output: (1, 2) - [no_yawn_prob, yawn_prob]
 *
 * Returns yawn probability (output[0][1]).
 */
class MouthClassifier(context: Context) {

    private val interpreter: Interpreter
    private val inputBuffer: ByteBuffer
    private val outputArray: Array<FloatArray>

    companion object {
        private const val MODEL_FILE = "mouth_cnn.tflite"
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

        inputBuffer = ByteBuffer.allocateDirect(1 * IMG_SIZE * IMG_SIZE * 1 * FLOAT_SIZE)
        inputBuffer.order(ByteOrder.nativeOrder())

        outputArray = Array(1) { FloatArray(NUM_CLASSES) }
    }

    /**
     * Predict yawn probability from a mouth crop bitmap.
     * @param bitmap The mouth region crop (any size, will be resized)
     * @return Yawn probability [0.0, 1.0]
     */
    fun predict(bitmap: Bitmap): Float {
        val resized = Bitmap.createScaledBitmap(bitmap, IMG_SIZE, IMG_SIZE, true)

        inputBuffer.rewind()
        val pixels = IntArray(IMG_SIZE * IMG_SIZE)
        resized.getPixels(pixels, 0, IMG_SIZE, 0, 0, IMG_SIZE, IMG_SIZE)

        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val gray = (0.299f * r + 0.587f * g + 0.114f * b) / 255.0f
            inputBuffer.putFloat(gray)
        }

        interpreter.run(inputBuffer, outputArray)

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
