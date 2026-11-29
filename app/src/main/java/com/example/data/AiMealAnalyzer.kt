package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.model.AiEstimatedItem
import com.example.model.AiMealAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

class AiMealAnalyzer {
    private val mealSchema = Schema.obj(
        properties = mapOf(
            "mealSummary" to Schema.string(
                description = "A concise 1-sentence description of the meal shown in the photo."
            ),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(
                            description = "Concise food item name (e.g., Grilled Chicken Breast, Steamed Jasmine Rice)."
                        ),
                        "calories" to Schema.integer(
                            description = "Estimated energy in kcal as a non-negative integer."
                        ),
                        "protein" to Schema.double(
                            description = "Estimated protein in grams."
                        ),
                        "carbs" to Schema.double(
                            description = "Estimated carbohydrates in grams."
                        ),
                        "fat" to Schema.double(
                            description = "Estimated fat in grams."
                        ),
                        "portionNote" to Schema.string(
                            description = "Short estimated serving size note (e.g., 1 cup, ~150g)."
                        )
                    )
                ),
                description = "Individual food items identified in the photo."
            )
        )
    )

    private val model by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = mealSchema
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config
        )
    }

    suspend fun analyzeMealPhoto(bitmap: Bitmap): AiMealAnalysis {
        val promptText = """
            Analyze this meal photo and estimate the nutrition for each distinct food item visible.
            Provide realistic portion estimates, calories (kcal), protein (g), carbs (g), and fat (g).
            If no food is visible, return an empty items array and explain briefly in mealSummary.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            model.generateContent(
                content {
                    image(bitmap)
                    text(promptText)
                }
            )
        }

        val jsonText = response.text
        if (jsonText.isNullOrBlank()) {
            throw IllegalStateException("AI returned an empty response. Please try another photo.")
        }

        return parseAnalysisJson(jsonText)
    }

    private fun parseAnalysisJson(jsonString: String): AiMealAnalysis {
        val root = JSONObject(jsonString)
        val summary = root.optString("mealSummary", "Meal analysis complete.")
        val itemsArray = root.optJSONArray("items")
        val items = buildList {
            if (itemsArray != null) {
                for (i in 0 until itemsArray.length()) {
                    val obj = itemsArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val calories = obj.optLong("calories", 0L).coerceIn(0L, 10000L)
                    val protein = obj.optDouble("protein", 0.0).coerceIn(0.0, 2000.0)
                    val carbs = obj.optDouble("carbs", 0.0).coerceIn(0.0, 2000.0)
                    val fat = obj.optDouble("fat", 0.0).coerceIn(0.0, 2000.0)
                    val portionNote = obj.optString("portionNote", "").trim()
                    add(
                        AiEstimatedItem(
                            localId = UUID.randomUUID().toString(),
                            name = name.take(100),
                            caloriesText = calories.toString(),
                            proteinText = formatMacro(protein),
                            carbsText = formatMacro(carbs),
                            fatText = formatMacro(fat),
                            portionNote = portionNote,
                            selected = true
                        )
                    )
                }
            }
        }
        return AiMealAnalysis(mealSummary = summary, items = items)
    }

    private fun formatMacro(value: Double): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }

    companion object {
        private const val TAG = "AiMealAnalyzer"

        suspend fun decodeAndResizeBitmap(
            context: Context,
            uri: Uri,
            maxSide: Int = 1024
        ): Bitmap = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: throw IllegalStateException("Unable to read selected image.")

            val origWidth = boundsOptions.outWidth
            val origHeight = boundsOptions.outHeight
            if (origWidth <= 0 || origHeight <= 0) {
                throw IllegalStateException("Selected file is not a valid image.")
            }

            var sampleSize = 1
            while (max(origWidth / sampleSize, origHeight / sampleSize) > maxSide * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampledBitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: throw IllegalStateException("Failed to decode image.")

            val rotationDegrees = try {
                resolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read EXIF orientation", e)
                0f
            }

            val rotated = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val result = Bitmap.createBitmap(
                    sampledBitmap, 0, 0, sampledBitmap.width, sampledBitmap.height, matrix, true
                )
                if (result != sampledBitmap) sampledBitmap.recycle()
                result
            } else {
                sampledBitmap
            }

            val largest = max(rotated.width, rotated.height)
            if (largest <= maxSide) {
                rotated
            } else {
                val scale = maxSide.toFloat() / largest.toFloat()
                val targetW = (rotated.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (rotated.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
                if (scaled != rotated) rotated.recycle()
                scaled
            }
        }
    }
}
