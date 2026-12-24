package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.theme.UiTextScale

/**
 * Selector accesible de tamaño de letra con vista previa en vivo.
 * La vista previa usa la misma densidad tipográfica que el resto de la app,
 * por lo que refleja el cambio inmediatamente al elegir una opción.
 */
@Composable
fun TextScaleSettingsCard(
    selectedScale: UiTextScale,
    onScaleSelected: (UiTextScale) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val secondaryText = Color(0xFFC5D2E0)
    val previewShape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B).copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.TextFields,
                    contentDescription = null,
                    tint = if (selectedScale == UiTextScale.NORMAL) secondaryText else accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tamaño de letra",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Elige cómo se ven los textos. Se combina con el tamaño de fuente del sistema.",
                    color = secondaryText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UiTextScale.entries.forEach { option ->
                val selected = option == selectedScale
                val shape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .clip(shape)
                        .background(
                            if (selected) accent.copy(alpha = 0.24f)
                            else Color(0xFF1E293B).copy(alpha = 0.7f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) accent else Color(0xFF334155),
                            shape = shape
                        )
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "${option.label}: ${option.description}"
                        }
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onScaleSelected(option) }
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = option.label.uppercase(),
                        color = if (selected) accent else Color.White,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.heightIn(min = 2.dp))
                    Text(
                        text = option.percentLabel,
                        color = secondaryText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(previewShape)
                .background(Color(0xFF101422))
                .border(1.dp, Color(0xFF334155), previewShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "VISTA PREVIA",
                color = accent,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "Luna Llena",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            Text(
                text = "Aura Test • Noche HUD",
                color = secondaryText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1
            )
            Text(
                text = "SYS://TEXTO LEGIBLE // ${selectedScale.percentLabel}",
                color = secondaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.6.sp,
                maxLines = 1
            )
        }
    }
}
