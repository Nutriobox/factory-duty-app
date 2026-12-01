package com.nutriobox.dutyallocation.ui.stock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutriobox.dutyallocation.data.stock.EffectiveRules
import com.nutriobox.dutyallocation.ui.theme.Fresh
import com.nutriobox.dutyallocation.ui.theme.InkMuted

/** Trim a quantity to a clean string (drops trailing zeros). */
fun fmtQty(n: Double): String {
    if (n == Math.floor(n) && !n.isInfinite()) return n.toLong().toString()
    return "%.3f".format(n).trimEnd('0').trimEnd('.')
}

/** The validation-status chip shown on the Stock Issue screens. */
@Composable
fun ValidationChip(rules: EffectiveRules, modifier: Modifier = Modifier) {
    val on = rules.fifo || rules.nearExpiry
    val parts = buildList {
        if (rules.fifo) add("FIFO")
        if (rules.nearExpiry) add("Expiry −${rules.days}d")
    }
    val color = if (on) Fresh else InkMuted
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (on) "✓ Validations: ${parts.joinToString(" · ")}" else "⚠︎ Validations OFF",
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

val PendingRed = Color(0xFFD23B3B)
val ExcessAmber = Color(0xFFE8793C)
