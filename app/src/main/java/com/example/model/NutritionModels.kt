package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MealType(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snack");

    companion object {
        fun fromRaw(raw: String?): MealType =
            entries.firstOrNull { it.name == raw } ?: SNACK
    }
}

enum class EntrySource(val label: String) {
    MANUAL("Manual"),
    AI_PHOTO("AI Photo");

    companion object {
        fun fromRaw(raw: String?): EntrySource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dailyGoal: Long = 2000L,
    val proteinGoal: Long = 120L,
    val carbsGoal: Long = 250L,
    val fatGoal: Long = 65L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FoodEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val calories: Long = 0L,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val date: String = "",
    val mealType: String = MealType.SNACK.name,
    val source: String = EntrySource.MANUAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMealType: MealType
        get() = MealType.fromRaw(mealType)

    val parsedSource: EntrySource
        get() = EntrySource.fromRaw(source)
}

data class DailyTotals(
    val calories: Long = 0L,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0
)

data class AiEstimatedItem(
    val localId: String,
    val name: String,
    val caloriesText: String,
    val proteinText: String,
    val carbsText: String,
    val fatText: String,
    val portionNote: String,
    val selected: Boolean = true
)

data class AiMealAnalysis(
    val mealSummary: String,
    val items: List<AiEstimatedItem>
)
