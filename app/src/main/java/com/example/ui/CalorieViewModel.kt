package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiMealAnalyzer
import com.example.data.NutritionRepository
import com.example.model.AiEstimatedItem
import com.example.model.AiMealAnalysis
import com.example.model.DailyTotals
import com.example.model.EntrySource
import com.example.model.FoodEntry
import com.example.model.MealType
import com.example.model.UserProfile
import com.example.util.DateUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanState {
    data object Idle : ScanState
    data class Analyzing(val bitmap: Bitmap) : ScanState
    data class Review(
        val bitmap: Bitmap,
        val analysis: AiMealAnalysis,
        val mealType: MealType
    ) : ScanState
    data class Error(val bitmap: Bitmap?, val message: String) : ScanState
}

data class DailySummaryPoint(
    val dateIso: String,
    val shortLabel: String,
    val calories: Long,
    val protein: Double,
    val carbs: Double,
    val fat: Double
)

class CalorieViewModel(
    private val repository: NutritionRepository,
    private val aiMealAnalyzer: AiMealAnalyzer,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(DateUtils.todayIso())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile, UiState<UserProfile>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user profile", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val foodEntriesState: StateFlow<UiState<List<FoodEntry>>> = repository.observeFoodEntries(currentUserId)
        .map<List<FoodEntry>, UiState<List<FoodEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing food entries", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load food entries"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val selectedDayEntries: StateFlow<List<FoodEntry>> = combine(
        foodEntriesState,
        _selectedDate
    ) { entriesState, date ->
        when (entriesState) {
            is UiState.Success -> entriesState.data.filter { it.date == date }
            else -> emptyList()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val selectedDayTotals: StateFlow<DailyTotals> = selectedDayEntries
        .map { items ->
            DailyTotals(
                calories = items.sumOf { it.calories },
                protein = items.sumOf { it.protein },
                carbs = items.sumOf { it.carbs },
                fat = items.sumOf { it.fat }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DailyTotals()
        )

    val weeklySummary: StateFlow<List<DailySummaryPoint>> = foodEntriesState
        .map { state ->
            val entries = (state as? UiState.Success)?.data.orEmpty()
            val byDate = entries.groupBy { it.date }
            DateUtils.lastNDaysIso(7).map { iso ->
                val dayItems = byDate[iso].orEmpty()
                DailySummaryPoint(
                    dateIso = iso,
                    shortLabel = DateUtils.formatShortWeekday(iso),
                    calories = dayItems.sumOf { it.calories },
                    protein = dayItems.sumOf { it.protein },
                    carbs = dayItems.sumOf { it.carbs },
                    fat = dayItems.sumOf { it.fat }
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId)
        }
    }

    fun selectDate(dateIso: String) {
        _selectedDate.value = dateIso
    }

    fun shiftSelectedDate(deltaDays: Int) {
        val next = DateUtils.shiftIsoDate(_selectedDate.value, deltaDays)
        val today = DateUtils.todayIso()
        if (next <= today) {
            _selectedDate.value = next
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun updateGoals(
        dailyGoal: Long,
        proteinGoal: Long,
        carbsGoal: Long,
        fatGoal: Long
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateGoals(
                userId = currentUserId,
                dailyGoal = dailyGoal,
                proteinGoal = proteinGoal,
                carbsGoal = carbsGoal,
                fatGoal = fatGoal
            )
            _isSaving.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Daily goals updated." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to update goals."
                }
            )
        }
    }

    fun addManualFood(
        name: String,
        calories: Long,
        protein: Double,
        carbs: Double,
        fat: Double,
        mealType: MealType,
        dateIso: String = _selectedDate.value
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val entry = FoodEntry(
                userId = currentUserId,
                name = name.trim(),
                calories = calories,
                protein = protein,
                carbs = carbs,
                fat = fat,
                date = dateIso,
                mealType = mealType.name,
                source = EntrySource.MANUAL.name
            )
            val result = repository.addFoodEntries(currentUserId, listOf(entry))
            _isSaving.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Added \"${entry.name}\"." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to add food entry."
                }
            )
        }
    }

    fun updateFoodEntry(
        entryId: String,
        name: String,
        calories: Long,
        protein: Double,
        carbs: Double,
        fat: Double,
        dateIso: String,
        mealType: MealType
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateFoodEntry(
                userId = currentUserId,
                entryId = entryId,
                name = name,
                calories = calories,
                protein = protein,
                carbs = carbs,
                fat = fat,
                date = dateIso,
                mealType = mealType
            )
            _isSaving.value = false
            result.fold(
                onSuccess = { _snackbarMessage.value = "Updated \"${name.trim()}\"." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to update entry."
                }
            )
        }
    }

    fun deleteFoodEntry(entry: FoodEntry) {
        viewModelScope.launch {
            val result = repository.deleteFoodEntry(currentUserId, entry.id)
            result.fold(
                onSuccess = { _snackbarMessage.value = "Removed \"${entry.name}\"." },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to remove entry."
                }
            )
        }
    }

    fun analyzeMealPhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            var decodedBitmap: Bitmap? = null
            try {
                decodedBitmap = AiMealAnalyzer.decodeAndResizeBitmap(context.applicationContext, uri)
                _scanState.value = ScanState.Analyzing(decodedBitmap)
                val analysis = aiMealAnalyzer.analyzeMealPhoto(decodedBitmap)
                _scanState.value = ScanState.Review(
                    bitmap = decodedBitmap,
                    analysis = analysis,
                    mealType = defaultMealTypeForCurrentHour()
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI meal analysis timed out", e)
                _scanState.value = ScanState.Error(
                    bitmap = decodedBitmap,
                    message = "Meal analysis timed out after 60 seconds. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI meal analysis failed", e)
                _scanState.value = ScanState.Error(
                    bitmap = decodedBitmap,
                    message = e.localizedMessage ?: "Could not analyze meal photo."
                )
            }
        }
    }

    fun retryAnalysis() {
        val currentError = _scanState.value as? ScanState.Error ?: return
        val bitmap = currentError.bitmap ?: return
        viewModelScope.launch {
            _scanState.value = ScanState.Analyzing(bitmap)
            try {
                val analysis = aiMealAnalyzer.analyzeMealPhoto(bitmap)
                _scanState.value = ScanState.Review(
                    bitmap = bitmap,
                    analysis = analysis,
                    mealType = defaultMealTypeForCurrentHour()
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI meal analysis retry timed out", e)
                _scanState.value = ScanState.Error(
                    bitmap = bitmap,
                    message = "Meal analysis timed out after 60 seconds. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI meal analysis retry failed", e)
                _scanState.value = ScanState.Error(
                    bitmap = bitmap,
                    message = e.localizedMessage ?: "Could not analyze meal photo."
                )
            }
        }
    }

    fun setReviewMealType(mealType: MealType) {
        val current = _scanState.value as? ScanState.Review ?: return
        _scanState.value = current.copy(mealType = mealType)
    }

    fun updateScannedItem(localId: String, transform: (AiEstimatedItem) -> AiEstimatedItem) {
        val current = _scanState.value as? ScanState.Review ?: return
        val updatedItems = current.analysis.items.map { item ->
            if (item.localId == localId) transform(item) else item
        }
        _scanState.value = current.copy(
            analysis = current.analysis.copy(items = updatedItems)
        )
    }

    fun saveScannedItems() {
        val current = _scanState.value as? ScanState.Review ?: return
        val selectedItems = current.analysis.items.filter { it.selected }
        if (selectedItems.isEmpty()) {
            _snackbarMessage.value = "Select at least one food item to save."
            return
        }

        val entries = mutableListOf<FoodEntry>()
        for (item in selectedItems) {
            val cleanName = item.name.trim()
            if (cleanName.isEmpty() || cleanName.length > 100) {
                _snackbarMessage.value = "Each food name must be 1 to 100 characters."
                return
            }
            val cal = item.caloriesText.toLongOrNull()
            if (cal == null || cal !in 0L..10000L) {
                _snackbarMessage.value = "Calories for \"$cleanName\" must be between 0 and 10,000."
                return
            }
            val pro = item.proteinText.toDoubleOrNull() ?: 0.0
            val carbs = item.carbsText.toDoubleOrNull() ?: 0.0
            val fat = item.fatText.toDoubleOrNull() ?: 0.0
            if (pro !in 0.0..2000.0 || carbs !in 0.0..2000.0 || fat !in 0.0..2000.0) {
                _snackbarMessage.value = "Macros for \"$cleanName\" must be between 0 and 2,000 g."
                return
            }
            entries.add(
                FoodEntry(
                    userId = currentUserId,
                    name = cleanName,
                    calories = cal,
                    protein = pro,
                    carbs = carbs,
                    fat = fat,
                    date = _selectedDate.value,
                    mealType = current.mealType.name,
                    source = EntrySource.AI_PHOTO.name
                )
            )
        }

        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addFoodEntries(currentUserId, entries)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _scanState.value = ScanState.Idle
                    _snackbarMessage.value = "Logged ${entries.size} item${if (entries.size == 1) "" else "s"} from meal photo."
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to save meal items."
                }
            )
        }
    }

    fun dismissScan() {
        _scanState.value = ScanState.Idle
    }

    private fun defaultMealTypeForCurrentHour(): MealType {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> MealType.BREAKFAST
            in 11..14 -> MealType.LUNCH
            in 17..22 -> MealType.DINNER
            else -> MealType.SNACK
        }
    }

    private companion object {
        const val TAG = "CalorieViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
