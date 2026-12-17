package com.brewmaster.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brewmaster.domain.model.BrewSymptom
import com.brewmaster.domain.usecase.BrewCoachAdvice
import com.brewmaster.presentation.theme.DarkBackground
import com.brewmaster.presentation.theme.DarkCard
import com.brewmaster.presentation.theme.LimeGreen
import com.brewmaster.presentation.theme.TextPrimary
import com.brewmaster.presentation.theme.TextSecondary

@Composable
fun PostBrewCoachOverlay(
    elapsedSec: Int,
    targetSec: Int,
    adviceFor: (BrewSymptom?) -> BrewCoachAdvice,
    /** The recipe's range, shown as the starting point for the real kettle temperature. */
    recipeTempMin: Int,
    recipeTempMax: Int,
    /** The roaster's tasting notes, one by one, to tick off what came through. Empty when unknown. */
    tastingNotes: List<String> = emptyList(),
    /**
     * [rating] is 1–5 when the cup should go to the journal, else null.
     * [kettleTemp] is the temperature the water really was, as set here.
     * [notesResult] is "Notes tasted: … Missed: …" once any note was ticked, else null.
     */
    onDone: (rating: Int?, symptom: BrewSymptom?, kettleTemp: Int, notesResult: String?) -> Unit
) {
    var selected by remember { mutableStateOf<BrewSymptom?>(null) }
    var rating by remember { mutableStateOf<Int?>(null) }
    var tasted by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun notesResult(): String? = notesResultText(tastingNotes, tasted)
    var kettleTemp by remember { mutableStateOf(((recipeTempMin + recipeTempMax) / 2).coerceIn(70, 100)) }
    val advice = remember(selected, elapsedSec, targetSec) { adviceFor(selected) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f))
            .blockTouchesBehind(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "How was the cup?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "Brew time ${formatTime(elapsedSec)} (target ${formatTime(targetSec)})",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )

            BrewSymptom.entries.chunked(2).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    rowItems.forEach { symptom ->
                        Surface(
                            onClick = { selected = symptom },
                            shape = RoundedCornerShape(12.dp),
                            color = DarkCard,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${symptom.emoji} ${symptom.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected == symptom) LimeGreen else TextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            if (tastingNotes.isNotEmpty()) {
                // The roaster's notes are the target: which of them came through?
                Text(
                    text = "Roaster's notes: tap the ones you tasted",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
                tastingNotes.chunked(2).forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        rowItems.forEach { note ->
                            val got = note in tasted
                            Surface(
                                onClick = { tasted = if (got) tasted - note else tasted + note },
                                shape = RoundedCornerShape(12.dp),
                                color = DarkCard,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = (if (got) "✓ " else "") + note,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (got) LimeGreen else TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
                notesResult()?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DarkCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    advice.timeNote?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = LimeGreen)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = advice.diagnosis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Next cup (change ONE thing):",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = advice.primaryFix,
                        style = MaterialTheme.typography.titleSmall,
                        color = LimeGreen,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    advice.secondaryFixes.forEach { fix ->
                        Text(
                            text = "· $fix",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // The journal keeps the water you really used, not the recipe's suggestion.
            Text(
                text = "Kettle temperature you used",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (kettleTemp > 70) LimeGreen else TextSecondary,
                    modifier = Modifier
                        .clickable(enabled = kettleTemp > 70) { kettleTemp -= 1 }
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                )
                Text(
                    text = "$kettleTemp °C",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "+",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (kettleTemp < 100) LimeGreen else TextSecondary,
                    modifier = Modifier
                        .clickable(enabled = kettleTemp < 100) { kettleTemp += 1 }
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                )
            }
            Text(
                text = if (recipeTempMin == recipeTempMax) "Recipe: $recipeTempMin °C" else "Recipe: $recipeTempMin–$recipeTempMax °C",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Text(
                text = "Rate it to save this brew to the journal",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { star ->
                    Text(
                        text = if ((rating ?: 0) >= star) "★" else "☆",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if ((rating ?: 0) >= star) LimeGreen else TextSecondary,
                        modifier = Modifier
                            .clickable { rating = if (rating == star) null else star }
                            .padding(6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onDone(rating, selected, kettleTemp, notesResult()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = LimeGreen,
                    contentColor = DarkBackground
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(52.dp)
            ) {
                Text(if (rating != null) "SAVE & DONE" else "DONE", fontWeight = FontWeight.Bold)
            }

            Text(
                text = "Skip without saving",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clickable { onDone(null, null, kettleTemp, null) }
                    .padding(8.dp)
            )
        }
    }
}

private fun formatTime(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

/**
 * "Notes tasted: a, b. Missed: c." once any note is ticked; null when none is, so
 * a skipped check is not recorded as "missed everything".
 */
fun notesResultText(all: List<String>, tasted: Set<String>): String? {
    if (all.isEmpty() || tasted.isEmpty()) return null
    val got = all.filter { it in tasted }
    val missed = all.filter { it !in tasted }
    return buildString {
        append("Notes tasted: ${got.joinToString(", ")}.")
        if (missed.isNotEmpty()) append(" Missed: ${missed.joinToString(", ")}.")
    }
}
