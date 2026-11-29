package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AiEstimatedItem
import com.example.model.FoodEntry
import com.example.model.MealType
import com.example.model.UserProfile
import com.example.ui.ScanState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualFoodDialog(
    initialEntry: FoodEntry?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, calories: Long, protein: Double, carbs: Double, fat: Double, mealType: MealType) -> Unit
) {
    var name by remember(initialEntry) { mutableStateOf(initialEntry?.name ?: "") }
    var caloriesText by remember(initialEntry) {
        mutableStateOf(initialEntry?.calories?.toString() ?: "")
    }
    var proteinText by remember(initialEntry) {
        mutableStateOf(initialEntry?.protein?.let { if (it == 0.0) "" else it.roundToInt().toString() } ?: "")
    }
    var carbsText by remember(initialEntry) {
        mutableStateOf(initialEntry?.carbs?.let { if (it == 0.0) "" else it.roundToInt().toString() } ?: "")
    }
    var fatText by remember(initialEntry) {
        mutableStateOf(initialEntry?.fat?.let { if (it == 0.0) "" else it.roundToInt().toString() } ?: "")
    }
    var mealType by remember(initialEntry) {
        mutableStateOf(initialEntry?.parsedMealType ?: MealType.LUNCH)
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialEntry == null) "Add Food Entry" else "Edit Food Entry",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(100)
                        errorText = null
                    },
                    label = { Text("Food name") },
                    placeholder = { Text("e.g. Grilled chicken bowl") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_food_name_input")
                )

                OutlinedTextField(
                    value = caloriesText,
                    onValueChange = {
                        caloriesText = it.filter { ch -> ch.isDigit() }.take(5)
                        errorText = null
                    },
                    label = { Text("Calories (kcal)") },
                    placeholder = { Text("e.g. 420") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_food_calories_input")
                )

                Text(
                    text = "Meal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MealType.entries.forEach { option ->
                        FilterChip(
                            selected = mealType == option,
                            onClick = { mealType = option },
                            label = { Text(option.label) }
                        )
                    }
                }

                Text(
                    text = "Macros (optional, grams)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = proteinText,
                        onValueChange = { proteinText = filterDecimal(it) },
                        label = { Text("Protein") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = carbsText,
                        onValueChange = { carbsText = filterDecimal(it) },
                        label = { Text("Carbs") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fatText,
                        onValueChange = { fatText = filterDecimal(it) },
                        label = { Text("Fat") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val cal = caloriesText.toLongOrNull()
                    val pro = proteinText.toDoubleOrNull() ?: 0.0
                    val carbs = carbsText.toDoubleOrNull() ?: 0.0
                    val fat = fatText.toDoubleOrNull() ?: 0.0
                    when {
                        trimmed.isEmpty() -> errorText = "Enter a food name."
                        cal == null || cal !in 0L..10000L -> errorText = "Enter calories from 0 to 10,000."
                        pro !in 0.0..2000.0 || carbs !in 0.0..2000.0 || fat !in 0.0..2000.0 -> {
                            errorText = "Macros must be between 0 and 2,000 g."
                        }
                        else -> onConfirm(trimmed, cal, pro, carbs, fat, mealType)
                    }
                },
                modifier = Modifier.testTag("manual_food_save_button")
            ) {
                Text(if (initialEntry == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun GoalSettingsDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onSave: (dailyGoal: Long, proteinGoal: Long, carbsGoal: Long, fatGoal: Long) -> Unit
) {
    var calorieText by remember(profile) { mutableStateOf(profile.dailyGoal.toString()) }
    var proteinText by remember(profile) { mutableStateOf(profile.proteinGoal.toString()) }
    var carbsText by remember(profile) { mutableStateOf(profile.carbsGoal.toString()) }
    var fatText by remember(profile) { mutableStateOf(profile.fatGoal.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Nutrition Goals") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = calorieText,
                    onValueChange = {
                        calorieText = it.filter { ch -> ch.isDigit() }.take(5)
                        errorText = null
                    },
                    label = { Text("Daily calorie goal (kcal)") },
                    supportingText = { Text("Allowed range: 500 – 10,000 kcal") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_calories_input")
                )

                TextButton(
                    onClick = {
                        val cal = (calorieText.toLongOrNull() ?: 2000L).coerceIn(500L, 10000L)
                        proteinText = ((cal * 0.30) / 4.0).roundToInt().toString()
                        carbsText = ((cal * 0.40) / 4.0).roundToInt().toString()
                        fatText = ((cal * 0.30) / 9.0).roundToInt().toString()
                    }
                ) {
                    Text("Auto-calculate balanced 30/40/30 macros")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = proteinText,
                        onValueChange = { proteinText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Protein (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = carbsText,
                        onValueChange = { carbsText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Carbs (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fatText,
                        onValueChange = { fatText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Fat (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cal = calorieText.toLongOrNull()
                    val pro = proteinText.toLongOrNull() ?: 0L
                    val carbs = carbsText.toLongOrNull() ?: 0L
                    val fat = fatText.toLongOrNull() ?: 0L
                    when {
                        cal == null || cal !in 500L..10000L -> {
                            errorText = "Calorie goal must be between 500 and 10,000 kcal."
                        }
                        pro !in 0L..1000L || fat !in 0L..1000L || carbs !in 0L..2000L -> {
                            errorText = "Macro targets are out of valid range."
                        }
                        else -> onSave(cal, pro, carbs, fat)
                    }
                },
                modifier = Modifier.testTag("goal_save_button")
            ) {
                Text("Save Goals")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiScanModal(
    scanState: ScanState,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onMealTypeSelected: (MealType) -> Unit,
    onItemUpdated: (String, (AiEstimatedItem) -> AiEstimatedItem) -> Unit,
    onSaveSelected: () -> Unit
) {
    if (scanState is ScanState.Idle) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "AI Meal Scan",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close AI scan"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (scanState) {
                    is ScanState.Analyzing -> {
                        Image(
                            bitmap = scanState.bitmap.asImageBitmap(),
                            contentDescription = "Meal photo being analyzed",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Identifying foods & estimating macros…",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Analyzing portion sizes with Gemini Vision",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    is ScanState.Error -> {
                        if (scanState.bitmap != null) {
                            Image(
                                bitmap = scanState.bitmap.asImageBitmap(),
                                contentDescription = "Captured meal photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = scanState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text("Close")
                            }
                            if (scanState.bitmap != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(onClick = onRetry) {
                                    Text("Try Again")
                                }
                            }
                        }
                    }

                    is ScanState.Review -> {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        bitmap = scanState.bitmap.asImageBitmap(),
                                        contentDescription = "Scanned meal photo",
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = scanState.analysis.mealSummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            item {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    MealType.entries.forEach { option ->
                                        FilterChip(
                                            selected = scanState.mealType == option,
                                            onClick = { onMealTypeSelected(option) },
                                            label = { Text(option.label) }
                                        )
                                    }
                                }
                            }

                            if (scanState.analysis.items.isEmpty()) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No distinct food items were detected in this image. Try retaking the photo in brighter lighting.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            } else {
                                items(scanState.analysis.items, key = { it.localId }) { item ->
                                    ScannedFoodEditorCard(
                                        item = item,
                                        onToggle = {
                                            onItemUpdated(item.localId) { it.copy(selected = !it.selected) }
                                        },
                                        onNameChange = { v ->
                                            onItemUpdated(item.localId) { it.copy(name = v.take(100)) }
                                        },
                                        onCaloriesChange = { v ->
                                            onItemUpdated(item.localId) {
                                                it.copy(caloriesText = v.filter { c -> c.isDigit() }.take(5))
                                            }
                                        },
                                        onProteinChange = { v ->
                                            onItemUpdated(item.localId) { it.copy(proteinText = filterDecimal(v)) }
                                        },
                                        onCarbsChange = { v ->
                                            onItemUpdated(item.localId) { it.copy(carbsText = filterDecimal(v)) }
                                        },
                                        onFatChange = { v ->
                                            onItemUpdated(item.localId) { it.copy(fatText = filterDecimal(v)) }
                                        }
                                    )
                                }
                            }

                            item {
                                Text(
                                    text = stringResource(R.string.ai_disclaimer),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))

                        val selectedCount = scanState.analysis.items.count { it.selected }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = onSaveSelected,
                                enabled = selectedCount > 0 && !isSaving,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("ai_save_selected_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Save ($selectedCount)")
                                }
                            }
                        }
                    }

                    ScanState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun ScannedFoodEditorCard(
    item: AiEstimatedItem,
    onToggle: () -> Unit,
    onNameChange: (String) -> Unit,
    onCaloriesChange: (String) -> Unit,
    onProteinChange: (String) -> Unit,
    onCarbsChange: (String) -> Unit,
    onFatChange: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = item.selected,
                    onCheckedChange = { onToggle() }
                )
                Column(modifier = Modifier.weight(1f)) {
                    if (item.portionNote.isNotBlank()) {
                        Text(
                            text = "Est. portion: ${item.portionNote}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = item.name,
                onValueChange = onNameChange,
                label = { Text("Food") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = item.caloriesText,
                    onValueChange = onCaloriesChange,
                    label = { Text("kcal") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = item.proteinText,
                    onValueChange = onProteinChange,
                    label = { Text("P (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = item.carbsText,
                    onValueChange = onCarbsChange,
                    label = { Text("C (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = item.fatText,
                    onValueChange = onFatChange,
                    label = { Text("F (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun ProfileDialog(
    displayName: String?,
    email: String?,
    onEditGoals: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account & Settings") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!email.isNullOrBlank()) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onEditGoals()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Edit Daily Calorie & Macro Goals")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSignOut,
                modifier = Modifier.testTag("sign_out_button")
            ) {
                Text(stringResource(R.string.sign_out_label))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun filterDecimal(raw: String): String {
    var hasDot = false
    return buildString {
        for (ch in raw) {
            if (ch.isDigit()) {
                append(ch)
            } else if (ch == '.' && !hasDot) {
                hasDot = true
                append(ch)
            }
            if (length >= 6) break
        }
    }
}
