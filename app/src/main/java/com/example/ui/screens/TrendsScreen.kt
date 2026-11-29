package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.UserProfile
import com.example.ui.DailySummaryPoint
import com.example.ui.UiState
import com.example.ui.theme.CarbsColor
import com.example.ui.theme.FatColor
import com.example.ui.theme.ProteinColor
import com.example.util.DateUtils
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun TrendsScreen(
    weeklySummary: List<DailySummaryPoint>,
    profileState: UiState<UserProfile>,
    selectedDate: String,
    onSelectDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: UserProfile()
    val loggedDays = weeklySummary.filter { it.calories > 0L }
    val avgCalories = if (loggedDays.isNotEmpty()) {
        loggedDays.sumOf { it.calories } / loggedDays.size
    } else 0L
    val daysOnTarget = loggedDays.count { it.calories <= profile.dailyGoal }
    val avgProtein = if (loggedDays.isNotEmpty()) loggedDays.sumOf { it.protein } / loggedDays.size else 0.0
    val avgCarbs = if (loggedDays.isNotEmpty()) loggedDays.sumOf { it.carbs } / loggedDays.size else 0.0
    val avgFat = if (loggedDays.isNotEmpty()) loggedDays.sumOf { it.fat } / loggedDays.size else 0.0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "7-Day Nutrition Trends",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryMetricTile(
                    title = "Daily Average",
                    value = "$avgCalories",
                    unit = "kcal",
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricTile(
                    title = "On Target",
                    value = "$daysOnTarget",
                    unit = "of ${loggedDays.size} logged days",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            WeeklyBarChartCard(
                points = weeklySummary,
                goalCalories = profile.dailyGoal,
                selectedDate = selectedDate
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Average Daily Macros",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Protein", style = MaterialTheme.typography.labelMedium, color = ProteinColor)
                            Text("${avgProtein.roundToInt()} g", style = MaterialTheme.typography.titleLarge)
                        }
                        Column {
                            Text("Carbs", style = MaterialTheme.typography.labelMedium, color = CarbsColor)
                            Text("${avgCarbs.roundToInt()} g", style = MaterialTheme.typography.titleLarge)
                        }
                        Column {
                            Text("Fat", style = MaterialTheme.typography.labelMedium, color = FatColor)
                            Text("${avgFat.roundToInt()} g", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Daily Breakdown (Tap to view)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(weeklySummary.reversed(), key = { it.dateIso }) { point ->
            val over = point.calories > profile.dailyGoal
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (point.dateIso == selectedDate) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectDate(point.dateIso) }
                    .testTag("trend_day_${point.dateIso}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = DateUtils.formatDisplayDate(point.dateIso),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "P ${point.protein.roundToInt()}g · C ${point.carbs.roundToInt()}g · F ${point.fat.roundToInt()}g",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "${point.calories} kcal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SummaryMetricTile(
    title: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeeklyBarChartCard(
    points: List<DailySummaryPoint>,
    goalCalories: Long,
    selectedDate: String
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val goalLineColor = MaterialTheme.colorScheme.tertiary

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Calorie Intake vs Goal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Goal: $goalCalories kcal",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val maxCal = max(
                goalCalories.toFloat() * 1.25f,
                (points.maxOfOrNull { it.calories } ?: goalCalories).toFloat() * 1.15f
            ).coerceAtLeast(1000f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                if (points.isEmpty()) return@Canvas

                val goalY = size.height * (1f - (goalCalories.toFloat() / maxCal)).coerceIn(0f, 1f)
                drawLine(
                    color = goalLineColor,
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )

                val slotWidth = size.width / points.size
                val barWidth = (slotWidth * 0.48f).coerceAtMost(28.dp.toPx())
                val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

                points.forEachIndexed { index, point ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val left = centerX - barWidth / 2f

                    drawRoundRect(
                        color = trackColor.copy(alpha = 0.45f),
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = corner
                    )

                    val fraction = (point.calories.toFloat() / maxCal).coerceIn(0f, 1f)
                    val barHeight = size.height * fraction
                    if (barHeight > 0f) {
                        val barColor = when {
                            point.calories > goalCalories -> errorColor
                            point.dateIso == selectedDate -> primaryColor
                            else -> primaryColor.copy(alpha = 0.78f)
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                points.forEach { point ->
                    Text(
                        text = point.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (point.dateIso == selectedDate) FontWeight.Bold else FontWeight.Normal,
                        color = if (point.dateIso == selectedDate) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
