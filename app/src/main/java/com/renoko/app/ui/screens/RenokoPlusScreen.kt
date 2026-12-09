package com.renoko.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoPlusBadge
import com.renoko.app.ui.theme.LocalRenokoColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.round

enum class RenokoPlusPlanId {
    YEARLY,
    MONTHLY
}

data class RenokoPlusPlan(
    val id: RenokoPlusPlanId,
    val title: String,
    val detail: String,
    val cta: String,
    val tag: String? = null
)

data class RenokoPlusComparisonRow(
    val feature: String,
    val free: String,
    val plus: String
)

/** Renoko Plus display pricing and comparison rows matching Figma "profile / plus (yearly|monthly)". */
object RenokoPlusCatalog {
    const val YEARLY_PRICE_PHP: Double = 1590.0
    const val MONTHLY_PRICE_PHP: Double = 199.0
    private const val CURRENCY_SYMBOL: String = "₱"

    /** Formats peso amounts as "₱1,590" for whole numbers or "₱132.50" when cents are present. */
    fun formatPeso(amount: Double): String {
        val isWhole = amount % 1.0 == 0.0
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            isGroupingUsed = true
            minimumFractionDigits = if (isWhole) 0 else 2
            maximumFractionDigits = if (isWhole) 0 else 2
        }
        return "$CURRENCY_SYMBOL${formatter.format(amount)}"
    }

    /** Whole-percent saving of yearly vs. 12 monthly payments, rounded down so savings are never overstated. */
    fun yearlySavingPercent(
        yearly: Double = YEARLY_PRICE_PHP,
        monthly: Double = MONTHLY_PRICE_PHP
    ): Int {
        if (monthly <= 0.0) return 0
        return floor((1.0 - yearly / (monthly * 12.0)) * 100.0).toInt().coerceAtLeast(0)
    }

    /** Equivalent monthly rate for the yearly plan, rounded to two decimal places. */
    fun yearlyPerMonth(yearly: Double = YEARLY_PRICE_PHP): Double {
        return round((yearly / 12.0) * 100.0) / 100.0
    }

    val plans: List<RenokoPlusPlan> = listOf(
        RenokoPlusPlan(
            id = RenokoPlusPlanId.YEARLY,
            title = "${formatPeso(YEARLY_PRICE_PHP)} per year",
            detail = "Save ${yearlySavingPercent()}%. That is ${formatPeso(yearlyPerMonth())} a month.",
            cta = "Subscribe for ${formatPeso(YEARLY_PRICE_PHP)} a year",
            tag = "Best value"
        ),
        RenokoPlusPlan(
            id = RenokoPlusPlanId.MONTHLY,
            title = "${formatPeso(MONTHLY_PRICE_PHP)} per month",
            detail = "Pay month by month.",
            cta = "Subscribe for ${formatPeso(MONTHLY_PRICE_PHP)} a month"
        )
    )

    val comparison: List<RenokoPlusComparisonRow> = listOf(
        RenokoPlusComparisonRow(feature = "Emergency help", free = "Yes", plus = "Yes"),
        RenokoPlusComparisonRow(feature = "Reminders", free = "2", plus = "Unlimited"),
        RenokoPlusComparisonRow(feature = "Check-ups and vitals", free = "Yes", plus = "Yes"),
        RenokoPlusComparisonRow(feature = "Prescription scanning", free = "No", plus = "Yes"),
        RenokoPlusComparisonRow(feature = "AI chat", free = "No", plus = "Yes"),
        RenokoPlusComparisonRow(feature = "People you manage", free = "Just you", plus = "Up to 5")
    )
}

/** Figma "profile / plus (yearly)" (71:2) and "(monthly)" (71:76). */
@Composable
fun RenokoPlusScreen(
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val cs = MaterialTheme.colorScheme
    var selectedPlanId by rememberSaveable { mutableStateOf(RenokoPlusPlanId.YEARLY) }
    var unavailableAction by remember { mutableStateOf<String?>(null) }

    val selectedPlan = RenokoPlusCatalog.plans.firstOrNull { it.id == selectedPlanId }
        ?: RenokoPlusCatalog.plans.first()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .testTag("renoko_plus_screen"),
        contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("plus_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = cs.onBackground
                    )
                }
                Text(
                    text = "Renoko Plus",
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onBackground
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RenokoPlusCatalog.plans.forEach { plan ->
                    PlusPlanOptionCard(
                        plan = plan,
                        selected = plan.id == selectedPlanId,
                        onSelect = { selectedPlanId = plan.id },
                        modifier = Modifier.testTag(
                            if (plan.id == RenokoPlusPlanId.YEARLY) {
                                "plus_plan_yearly"
                            } else {
                                "plus_plan_monthly"
                            }
                        )
                    )
                }
            }
        }

        item {
            PlusComparisonTable()
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RenokoButton(
                    label = selectedPlan.cta,
                    variant = RenokoButtonStyle.PRIMARY,
                    block = true,
                    onClick = { unavailableAction = "Subscribing" },
                    modifier = Modifier.testTag("plus_subscribe_button")
                )

                Text(
                    text = "Renews automatically until you cancel. You can cancel any time in your Google Play account. Google Play shows the final price before you pay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )

                RenokoButton(
                    label = "Restore purchases",
                    variant = RenokoButtonStyle.TEXT,
                    block = true,
                    onClick = { unavailableAction = "Restoring purchases" },
                    modifier = Modifier.testTag("plus_restore_button")
                )

                Text(
                    text = "Emergency help is free and always will be. It never needs a subscription or an account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }

    unavailableAction?.let { action ->
        AlertDialog(
            onDismissRequest = { unavailableAction = null },
            title = { Text("$action is not available yet") },
            text = { Text("This test version cannot take payments. Nothing was charged.") },
            confirmButton = {
                TextButton(
                    onClick = { unavailableAction = null },
                    modifier = Modifier.testTag("plus_dialog_ok_button")
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlusPlanOptionCard(
    plan: RenokoPlusPlan,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val fgColor = if (selected) cs.onPrimaryContainer else cs.onSurface
    val detailColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
    val a11yLabel = buildString {
        append(plan.title)
        if (plan.tag != null) append(", ${plan.tag}")
        append(". ${plan.detail}")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) cs.primaryContainer else cs.surface,
        border = BorderStroke(2.dp, if (selected) cs.primary else cs.outline),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yLabel
            }
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = plan.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = fgColor
                    )
                    if (plan.tag != null) {
                        RenokoPlusBadge(label = plan.tag)
                    }
                }
                Text(
                    text = plan.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = detailColor
                )
            }
            if (selected) {
                Icon(
                    imageVector = RenokoIcons.Check,
                    contentDescription = "Selected",
                    tint = cs.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun PlusComparisonTable(
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val valueColWidth = (88f * fontScale).dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("plus_comparison_table"),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, ext.divider)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f))
                Text(
                    text = "Free",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(valueColWidth)
                )
                Text(
                    text = "Plus",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(valueColWidth)
                )
            }
            HorizontalDivider(color = ext.divider)

            RenokoPlusCatalog.comparison.forEachIndexed { index, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${row.feature}. Free: ${row.free}. Plus: ${row.plus}."
                        }
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.feature,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = row.free,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(valueColWidth)
                    )
                    Text(
                        text = row.plus,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(valueColWidth)
                    )
                }
                if (index < RenokoPlusCatalog.comparison.lastIndex) {
                    HorizontalDivider(color = ext.divider)
                }
            }
        }
    }
}
