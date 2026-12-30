package dev.stepwise.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp

@Composable
fun StepField(
    value: String, change: (String) -> Unit, hint: String,
    enabled: Boolean = true, lines: Int = 1, search: Boolean = false,
    secret: Boolean = false, labeled: Boolean = false,
    submit: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val radius by animateDpAsState(if (focused) 18.dp else 28.dp, label = "Field focus")
    val colors = MaterialTheme.colorScheme
    val pulse = LocalPulse.current
    LaunchedEffect(focused) { if (focused) pulse(LightTick) }
    TextField(
        value, change, Modifier.fillMaxWidth().heightIn(min = 60.dp), enabled = enabled,
        interactionSource = source, shape = RoundedCornerShape(radius),
        textStyle = StepwiseType.bodyLarge,
        label = if (labeled) ({ Text(hint) }) else null,
        placeholder = if (!labeled) ({ Text(hint) }) else null,
        leadingIcon = if (search) ({ Icon(painterResource(R.drawable.ph_magnifying_glass_bold), null) }) else null,
        trailingIcon = trailing,
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 9,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
            imeAction = when {
                submit != null -> ImeAction.Done
                search -> ImeAction.Search
                else -> ImeAction.Default
            }
        ),
        keyboardActions = if (submit == null) KeyboardActions.Default else KeyboardActions(onDone = { submit() }),
        colors = TextFieldDefaults.colors(
            unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedContainerColor = colors.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedLabelColor = colors.primary
        )
    )
}
