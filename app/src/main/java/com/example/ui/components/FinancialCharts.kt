package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.model.AgingBuckets
import com.example.model.CashForecastPoint
import com.example.model.WeeklyCashNeedPoint
import com.example.ui.theme.AmberMutedBg
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMutedBg
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldMutedBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IvoryText
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TabularMetricStyle
import kotlin.math.max
import kotlin.math.min

@Composable
fun FintechCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SlateElevated,
    borderColor: Color = SlateBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
fun HealthScoreGauge(
    score: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    val activeColor = when {
        score >= 75 -> EmeraldPrimary
        score >= 55 -> AmberWarning
        else -> CoralAlert
    }
    Box(
        modifier = modifier.size(92.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(86.dp)) {
            val strokeWidth = 9.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            drawArc(
                color = SlateContainer,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = 140f,
                sweepAngle = (260f * (score.coerceIn(0, 100) / 100f)),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = TabularMetricStyle,
                color = IvoryText,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = SlateTextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun CccCycleBreakdownBar(
    dsoDays: Int,
    dioDays: Int,
    dpoDays: Int,
    cccDays: Int,
    lang: AppLanguage,
    onConceptClick: ((FinancialConcept) -> Unit)? = null,
) {
    val totalSpan = max(dsoDays + dioDays + dpoDays, 1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(SlateContainer)
        ) {
            Box(
                modifier = Modifier
                    .weight((dsoDays / totalSpan).coerceAtLeast(0.05f))
                    .height(12.dp)
                    .background(CyanInfo)
            )
            Box(
                modifier = Modifier
                    .weight((dioDays / totalSpan).coerceAtLeast(0.05f))
                    .height(12.dp)
                    .background(AmberWarning)
            )
            Box(
                modifier = Modifier
                    .weight((dpoDays / totalSpan).coerceAtLeast(0.05f))
                    .height(12.dp)
                    .background(EmeraldPrimary)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LegendItem(
                color = CyanInfo,
                label = "DSO",
                value = CurrencyFormatter.formatDays(dsoDays.toDouble(), lang),
                concept = FinancialConcept.DSO,
                onConceptClick = onConceptClick,
                lang = lang,
            )
            LegendItem(
                color = AmberWarning,
                label = "DIO",
                value = CurrencyFormatter.formatDays(dioDays.toDouble(), lang),
                concept = FinancialConcept.DIO,
                onConceptClick = onConceptClick,
                lang = lang,
            )
            LegendItem(
                color = EmeraldPrimary,
                label = "DPO",
                value = "-${CurrencyFormatter.formatDays(dpoDays.toDouble(), lang)}",
                concept = FinancialConcept.DPO,
                onConceptClick = onConceptClick,
                lang = lang,
            )
            LegendItem(
                color = if (cccDays > 65) CoralAlert else EmeraldBright,
                label = "CCC",
                value = CurrencyFormatter.formatDays(cccDays.toDouble(), lang),
                concept = FinancialConcept.CCC,
                onConceptClick = onConceptClick,
                lang = lang,
            )
        }
        if (onConceptClick != null) {
            Text(
                text = if (lang == AppLanguage.VI) {
                    "Chạm vào DSO, DIO, DPO hoặc CCC để xem giải thích & mẹo tối ưu"
                } else {
                    "Tap DSO, DIO, DPO, or CCC for definitions & optimization tips"
                },
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextMuted,
            )
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
    value: String,
    concept: FinancialConcept? = null,
    onConceptClick: ((FinancialConcept) -> Unit)? = null,
    lang: AppLanguage = AppLanguage.VI,
) {
    val clickableModifier = if (concept != null && onConceptClick != null) {
        Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .testTag("ccc_tip_${concept.name.lowercase()}")
            .clickable { onConceptClick(concept) }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    } else {
        Modifier
    }
    Column(
        modifier = clickableModifier,
        horizontalAlignment = Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
            if (concept != null && onConceptClick != null) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = if (lang == AppLanguage.VI) "Giải thích $label" else "Explain $label",
                    tint = CyanInfo,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Text(value, style = TabularCompactStyle, color = IvoryText)
    }
}

@Composable
fun AgingDistributionBar(
    aging: AgingBuckets,
    lang: AppLanguage,
) {
    val total = aging.totalMillion.coerceAtLeast(1.0)
    val segments = listOf(
        Triple(if (lang == AppLanguage.VI) "Trong hạn" else "Current", aging.currentMillion, EmeraldPrimary),
        Triple("1–30d", aging.days1To30Million, CyanInfo),
        Triple("31–60d", aging.days31To60Million, AmberWarning),
        Triple("60+d", aging.days60PlusMillion, CoralAlert),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(SlateContainer)
        ) {
            segments.forEach { (_, amount, color) ->
                if (amount > 0.0) {
                    Box(
                        modifier = Modifier
                            .weight((amount / total).toFloat().coerceAtLeast(0.03f))
                            .height(10.dp)
                            .background(color)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            segments.forEach { (title, amount, color) ->
                LegendItem(
                    color = color,
                    label = title,
                    value = CurrencyFormatter.formatVndMillion(amount, lang)
                )
            }
        }
    }
}

@Composable
fun CashForecastChart(
    points: List<CashForecastPoint>,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
) {
    if (points.size < 2) return
    val allValues = points.flatMap { listOf(it.baselineCashMillion, it.simulatedCashMillion) }
    val minVal = (allValues.minOrNull() ?: 0.0) * 0.85
    val maxVal = max((allValues.maxOrNull() ?: 1000.0) * 1.1, minVal + 500.0)
    val range = (maxVal - minVal).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(EmeraldPrimary))
                    Text(
                        if (lang == AppLanguage.VI) "Kịch bản tối ưu" else "Simulated",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SlateTextMuted))
                    Text(
                        if (lang == AppLanguage.VI) "Hiện trạng" else "Baseline",
                        style = MaterialTheme.typography.labelMedium,
                        color = SlateTextSecondary
                    )
                }
            }
            Text(
                CurrencyFormatter.formatVndMillion(maxVal, lang),
                style = TabularCompactStyle,
                color = SlateTextMuted
            )
        }

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SlateContainer.copy(alpha = 0.45f))
                .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            val stepX = size.width / (points.size - 1).toFloat()
            fun yFor(value: Double): Float {
                val normalized = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
                return size.height - (normalized * size.height)
            }

            // Grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = SlateBorder.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Baseline dashed path
            val baselinePath = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = yFor(pt.baselineCashMillion)
                if (idx == 0) baselinePath.moveTo(x, y) else baselinePath.lineTo(x, y)
            }
            drawPath(
                path = baselinePath,
                color = SlateTextMuted,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            )

            // Simulated path & area fill
            val simPath = Path()
            val fillPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = yFor(pt.simulatedCashMillion)
                if (idx == 0) {
                    simPath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    simPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (idx == points.lastIndex) {
                    fillPath.lineTo(x, size.height)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        EmeraldPrimary.copy(alpha = 0.28f),
                        EmeraldPrimary.copy(alpha = 0.02f)
                    )
                )
            )
            drawPath(
                path = simPath,
                color = EmeraldBright,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = yFor(pt.simulatedCashMillion)
                drawCircle(
                    color = EmeraldBright,
                    radius = 4.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = if (lang == AppLanguage.VI) pt.labelVi else pt.labelEn,
                    style = MaterialTheme.typography.labelMedium,
                    color = SlateTextMuted
                )
            }
        }
    }
}

@Composable
fun WeeklyCashPreparationChart(
    weeks: List<WeeklyCashNeedPoint>,
    showOutflowMode: Boolean,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
) {
    if (weeks.isEmpty()) return
    val values = weeks.flatMap {
        if (showOutflowMode) {
            listOf(it.baselineOutflowMillion, it.simulatedOutflowMillion)
        } else {
            listOf(it.baselineCashToPrepareMillion, it.simulatedCashToPrepareMillion)
        }
    }
    val maxVal = max((values.maxOrNull() ?: 0.0) * 1.15, 200.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(AmberWarning))
                    Text(
                        if (lang == AppLanguage.VI) "Hiện trạng" else "Baseline",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberWarning
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(EmeraldBright))
                    Text(
                        if (lang == AppLanguage.VI) "Sau điều chỉnh" else "Adjusted",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright
                    )
                }
            }
            Text(
                CurrencyFormatter.formatVndMillion(maxVal, lang),
                style = TabularCompactStyle,
                color = SlateTextMuted
            )
        }

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SlateContainer.copy(alpha = 0.45f))
                .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = SlateBorder.copy(alpha = 0.55f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val groupWidth = size.width / weeks.size.toFloat()
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(6.dp.toPx())
            val gapBetweenBars = (groupWidth * 0.08f).coerceAtLeast(3.dp.toPx())
            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            weeks.forEachIndexed { idx, w ->
                val baseVal = if (showOutflowMode) w.baselineOutflowMillion else w.baselineCashToPrepareMillion
                val simVal = if (showOutflowMode) w.simulatedOutflowMillion else w.simulatedCashToPrepareMillion

                val baseH = ((baseVal / maxVal).toFloat().coerceIn(0f, 1f) * size.height)
                val simH = ((simVal / maxVal).toFloat().coerceIn(0f, 1f) * size.height)

                val centerX = idx * groupWidth + groupWidth / 2f
                val baseLeft = centerX - gapBetweenBars / 2f - barWidth
                val simLeft = centerX + gapBetweenBars / 2f

                val minVisHeight = if (baseVal > 0.0) max(baseH, 3.dp.toPx()) else 2.dp.toPx()
                val simVisHeight = if (simVal > 0.0) max(simH, 3.dp.toPx()) else 2.dp.toPx()

                drawRoundRect(
                    color = if (baseVal > 0.0) AmberWarning else SlateBorder.copy(alpha = 0.5f),
                    topLeft = Offset(baseLeft, size.height - minVisHeight),
                    size = Size(barWidth, minVisHeight),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = if (simVal > 0.0) EmeraldBright else EmeraldPrimary.copy(alpha = 0.35f),
                    topLeft = Offset(simLeft, size.height - simVisHeight),
                    size = Size(barWidth, simVisHeight),
                    cornerRadius = corner
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            weeks.forEach { w ->
                Text(
                    text = if (lang == AppLanguage.VI) "T${w.weekIndex}" else w.labelEn,
                    style = MaterialTheme.typography.labelMedium,
                    color = SlateTextMuted
                )
            }
        }
    }
}

fun validationColors(status: String): Pair<Color, Color> = when (status) {
    "VALID" -> EmeraldBright to EmeraldMutedBg
    "WARNING" -> AmberWarning to AmberMutedBg
    else -> CoralAlert to CoralMutedBg
}
