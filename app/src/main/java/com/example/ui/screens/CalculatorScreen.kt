package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.engine.CalcAngleMode
import com.example.engine.CalculatorEngine
import com.example.engine.CoordinateEngine
import com.example.engine.SurveyMathEngine
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyGreen
import java.util.Locale

@Composable
fun CalculatorScreen(onBack: () -> Unit) {
    val s = LocalStrings.current
    var expression by remember { mutableStateOf("") }
    var displayResult by remember { mutableStateOf("0") }
    var angleMode by remember { mutableStateOf(CalcAngleMode.DEG) }
    var memory by remember { mutableDoubleStateOf(0.0) }
    var dmsOutput by remember { mutableStateOf<String?>(null) }

    // Quick Polar <-> Rectangular Coordinate panel
    var showCoordPanel by remember { mutableStateOf(false) }
    var polN by remember { mutableStateOf("100") }
    var polE by remember { mutableStateOf("100") }
    var polResult by remember { mutableStateOf("") }

    fun evaluateNow() {
        if (expression.isBlank()) return
        runCatching {
            val v = CalculatorEngine.evaluate(expression, angleMode)
            displayResult = CalculatorEngine.formatResult(v)
            dmsOutput = CoordinateEngine.ddToDms(v).format()
        }.onFailure {
            displayResult = it.message ?: "Error"
            dmsOutput = null
        }
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolCalculator,
                subtitle = "991-Class Scientific • DMS • Polar/Rec",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // LCD Engineering Display
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.End) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "MODE: ${angleMode.name}  |  M=${CalculatorEngine.formatResult(memory)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        dmsOutput?.let {
                            Text("DMS: $it", style = MaterialTheme.typography.labelSmall, color = SurveyGreen)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = expression.ifBlank { "0" },
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        textAlign = TextAlign.End,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = displayResult,
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.testTag("calc_display")
                    )
                }
            }

            // Angle Mode & Memory Strip
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                CalcAngleMode.entries.forEach { m ->
                    FilterChip(selected = angleMode == m, onClick = { angleMode = m }, label = { Text(m.name) })
                }
                Spacer(Modifier.weight(1f))
                FilterChip(selected = showCoordPanel, onClick = { showCoordPanel = !showCoordPanel }, label = { Text("Pol/Rec") })
            }

            if (showCoordPanel) {
                SectionCard(title = "Rectangular ↔ Polar Coordinate Helper") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(polN, { polN = it }, "dN / R", Modifier.weight(1f))
                        NumericField(polE, { polE = it }, "dE / θ°", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val inv = SurveyMathEngine.inverse(0.0, 0.0, 0.0, polN.toDoubleOrNull() ?: 0.0, polE.toDoubleOrNull() ?: 0.0, 0.0)
                            polResult = "Pol: r=${String.format(Locale.US, "%.4f", inv.horizontalDistance)}, θ=${CoordinateEngine.ddToDms(inv.azimuthDeg).format()}"
                        }, modifier = Modifier.weight(1f)) { Text("Pol(dN,dE)") }
                        OutlinedButton(onClick = {
                            val (n, e, _) = SurveyMathEngine.polar(0.0, 0.0, 0.0, polE.toDoubleOrNull() ?: 0.0, polN.toDoubleOrNull() ?: 0.0)
                            polResult = "Rec: dN=${String.format(Locale.US, "%.4f", n)}, dE=${String.format(Locale.US, "%.4f", e)}"
                        }, modifier = Modifier.weight(1f)) { Text("Rec(R,θ)") }
                    }
                    if (polResult.isNotBlank()) Text(polResult, style = MaterialTheme.typography.labelMedium, color = SurveyGreen)
                }
            }

            // Scientific Keys
            val sciRows = listOf(
                listOf("sin(", "cos(", "tan(", "asin(", "acos("),
                listOf("atan(", "log(", "ln(", "sqrt(", "^2"),
                listOf("(", ")", "pi", "!", "1/"),
                listOf("MC", "MR", "M+", "M-", "DEL")
            )
            sciRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        FilledTonalButton(
                            onClick = {
                                when (key) {
                                    "DEL" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
                                    "MC" -> memory = 0.0
                                    "MR" -> expression += CalculatorEngine.formatResult(memory)
                                    "M+" -> memory += displayResult.toDoubleOrNull() ?: 0.0
                                    "M-" -> memory -= displayResult.toDoubleOrNull() ?: 0.0
                                    else -> expression += key
                                }
                            },
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 2.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(key, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }

            // Primary Numeric Pad
            val numRows = listOf(
                listOf("7", "8", "9", "÷", "AC"),
                listOf("4", "5", "6", "×", "^"),
                listOf("1", "2", "3", "-", "%"),
                listOf("0", ".", "DMS", "+", "=")
            )
            numRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        val isEquals = key == "="
                        val isClear = key == "AC"
                        Button(
                            onClick = {
                                when (key) {
                                    "AC" -> { expression = ""; displayResult = "0"; dmsOutput = null }
                                    "=" -> evaluateNow()
                                    "DMS" -> {
                                        val v = displayResult.toDoubleOrNull() ?: expression.toDoubleOrNull()
                                        if (v != null) dmsOutput = CoordinateEngine.ddToDms(v).format()
                                    }
                                    else -> expression += key
                                }
                            },
                            colors = when {
                                isEquals -> ButtonDefaults.buttonColors(containerColor = SurveyGreen)
                                isClear -> ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                else -> ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)
                            },
                            border = if (!isEquals && !isClear) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)) else null,
                            contentPadding = PaddingValues(vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("calc_key_$key")
                        ) {
                            Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
