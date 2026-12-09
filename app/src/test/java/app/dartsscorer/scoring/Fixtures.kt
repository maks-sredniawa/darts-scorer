package app.dartsscorer.scoring

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Files `darts-ml phone-fixtures` writes from the Python reference (ml/README.md, *Phase 1's gate*). */
object Fixtures {
    fun text(name: String): String =
        checkNotNull(Fixtures::class.java.getResource("/scoring/$name")) { "no fixture $name" }.readText()

    fun json(name: String): JsonElement = Json.parseToJsonElement(text(name))

    fun doubles(element: JsonElement): DoubleArray = element.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()

    fun ints(element: JsonElement): IntArray = element.jsonArray.map { it.jsonPrimitive.int }.toIntArray()

    /** A head written sparse: per-channel defaults (the fill for heat channels, 0 for offsets), then its cells. */
    fun tensor(element: JsonElement): Tensor3 {
        val record = element.jsonObject
        val (channels, height, width) = ints(record.getValue("shape")).toList()
        val (heatFrom, heatTo) = ints(record.getValue("heat")).toList()
        val fill =
            record
                .getValue("fill")
                .jsonPrimitive.double
                .toFloat()
        val plane = height * width
        val data = FloatArray(channels * plane)
        for (channel in heatFrom until heatTo) data.fill(fill, channel * plane, (channel + 1) * plane)
        for (cell in record.getValue("cells").jsonArray) {
            val pair = cell as JsonArray
            data[pair[0].jsonPrimitive.int] = pair[1].jsonPrimitive.double.toFloat()
        }
        return Tensor3(channels, height, width, data)
    }

    val WHOLE_DART_CASES = listOf("whole-three-darts", "whole-merged", "whole-cut")
}

/** A `whole-*.json`: one Photo's first-pass heads, its 0.67 framing and `dart` head, and Python's reading. */
class WholeDartCase(
    val name: String,
) {
    private val record = Fixtures.json("$name.json").jsonObject
    val width = record.getValue("width").jsonPrimitive.int
    val height = record.getValue("height").jsonPrimitive.int
    val first =
        record.getValue("first").jsonObject.let {
            Heads(Fixtures.tensor(it.getValue("board")), Fixtures.tensor(it.getValue("entry")))
        }
    val framing = Fixtures.doubles(record.getValue("framing"))
    val dart = Fixtures.tensor(record.getValue("dart"))

    /** Each find as Entry x, y, Rear x, y in input pixels, then its confidence. */
    val finds = record.getValue("finds").jsonArray.map(Fixtures::doubles)
    val located: JsonObject = record.getValue("located").jsonObject
    val toBoard = Fixtures.doubles(located.getValue("to_board"))
}
