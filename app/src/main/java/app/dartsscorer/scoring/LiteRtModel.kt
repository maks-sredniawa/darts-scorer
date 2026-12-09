package app.dartsscorer.scoring

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * The shipped model (`assets/model/`, phase-1.md §2) on LiteRT's Interpreter, on the CPU. The input
 * size and both heads' shapes are read from the model, so swapping it is a change of file alone.
 * Not thread-safe: one Photo at a time.
 */
class LiteRtModel(
    context: Context,
    val threads: Int = DEFAULT_THREADS,
    asset: String = MODEL_ASSET,
) : KeypointModel,
    Closeable {
    private val interpreted = Interpreted(context, asset, threads)
    private val boardIndex = interpreted.orClose { outputWith(Decoding.CALIBRATION_CHANNELS + 2) }
    private val entryIndex = interpreted.orClose { outputWith(3) }
    override val inputSize: Int get() = interpreted.inputSize

    override fun run(input: FloatArray): Heads {
        interpreted.run(input)
        return Heads(interpreted.tensor(boardIndex), interpreted.tensor(entryIndex))
    }

    override fun close() = interpreted.close()

    companion object {
        const val MODEL_ASSET = "model/darts.tflite"

        /** Chosen by R2, phase-1.md §2. */
        const val DEFAULT_THREADS = 2
    }
}

/** The whole-dart model (phase-W.md §2), as [LiteRtModel] runs the shipped one; only its `dart` head is read. */
class LiteRtDartModel(
    context: Context,
    val threads: Int = LiteRtModel.DEFAULT_THREADS,
    asset: String = MODEL_ASSET,
) : DartModel,
    Closeable {
    private val interpreted = Interpreted(context, asset, threads)
    private val dartIndex = interpreted.orClose { outputWith(DartDecode.CHANNELS) }
    override val inputSize: Int get() = interpreted.inputSize

    override fun run(input: FloatArray): Tensor3 {
        interpreted.run(input)
        return interpreted.tensor(dartIndex)
    }

    override fun close() = interpreted.close()

    companion object {
        const val MODEL_ASSET = "model/darts-whole.tflite"
    }
}

private class Interpreted(
    context: Context,
    asset: String,
    threads: Int,
) : Closeable {
    private val interpreter = Interpreter(map(context, asset), Interpreter.Options().setNumThreads(threads))
    val inputSize: Int
    private val input: ByteBuffer
    private val shapes: Map<Int, IntArray>
    private val outputs: Map<Int, ByteBuffer>

    init {
        try {
            val shape = interpreter.getInputTensor(0).shape()
            check(shape.size == 4 && shape[0] == 1 && shape[1] == 3 && shape[2] == shape[3]) {
                "the model's input is ${shape.contentToString()}, not 1×3×n×n"
            }
            inputSize = shape[2]
            input = direct(3 * inputSize * inputSize)
            shapes = (0 until interpreter.outputTensorCount).associateWith { interpreter.getOutputTensor(it).shape() }
            outputs = shapes.mapValues { (_, s) -> direct(s.fold(1) { a, b -> a * b }) }
        } catch (e: Throwable) {
            // The caller never gets an instance to close, so the native interpreter is freed here.
            interpreter.close()
            throw e
        }
    }

    fun outputWith(channels: Int): Int = shapes.entries.single { it.value[1] == channels }.key

    /** [block] on this, closing it if [block] throws: the model wrapping it is never built to close it. */
    fun <T> orClose(block: Interpreted.() -> T): T =
        try {
            block()
        } catch (e: Throwable) {
            close()
            throw e
        }

    fun run(input: FloatArray) {
        this.input.rewind()
        this.input.asFloatBuffer().put(input)
        outputs.values.forEach(ByteBuffer::rewind)
        interpreter.runForMultipleInputsOutputs(arrayOf<Any>(this.input), outputs)
    }

    fun tensor(index: Int): Tensor3 {
        val shape = shapes.getValue(index)
        val buffer = outputs.getValue(index)
        buffer.rewind()
        val values = FloatArray(shape[1] * shape[2] * shape[3])
        buffer.asFloatBuffer().get(values)
        return Tensor3(shape[1], shape[2], shape[3], values)
    }

    override fun close() = interpreter.close()

    private companion object {
        fun direct(floats: Int): ByteBuffer = ByteBuffer.allocateDirect(4 * floats).order(ByteOrder.nativeOrder())

        /** Memory-mapped, which is why the asset is stored uncompressed (`androidResources.noCompress`). */
        fun map(
            context: Context,
            asset: String,
        ): MappedByteBuffer =
            context.assets.openFd(asset).use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { stream ->
                    stream.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
                }
            }
    }
}

/** A Photo written by `MediaFiles`, decoded for [PhotoReader]; null when the file is missing or unreadable. */
fun decodePhoto(file: File): RgbImage? {
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
    return try {
        RgbImage(bitmap.width, bitmap.height, IntArray(bitmap.width * bitmap.height)).also {
            bitmap.getPixels(it.pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }
    } finally {
        bitmap.recycle()
    }
}
