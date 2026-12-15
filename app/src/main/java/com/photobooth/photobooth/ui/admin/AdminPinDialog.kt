package com.photobooth.photobooth.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.photobooth.photobooth.R
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import com.photobooth.photobooth.util.PinHasher
import kotlinx.coroutines.delay

@Composable
fun AdminPinDialog(
    expectedPinHash: String,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockSecondsRemaining by remember { mutableIntStateOf(0) }

    LaunchedEffect(lockSecondsRemaining) {
        if (lockSecondsRemaining > 0) {
            delay(1000)
            lockSecondsRemaining--
            if (lockSecondsRemaining == 0) {
                failedAttempts = 0
            }
        }
    }

    fun onDigitPressed(digit: String) {
        if (lockSecondsRemaining > 0 || enteredPin.length >= 4) return
        val nextPin = enteredPin + digit
        enteredPin = nextPin
        if (nextPin.length == 4) {
            if (PinHasher.verify(nextPin, expectedPinHash)) {
                enteredPin = ""
                failedAttempts = 0
                onSuccess()
            } else {
                val nextFailures = failedAttempts + 1
                failedAttempts = nextFailures
                enteredPin = ""
                if (nextFailures >= 3) {
                    lockSecondsRemaining = 30
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = StudioCardSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.admin_pin_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.admin_pin_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // 4-dot PIN indicator
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    repeat(4) { index ->
                        val filled = index < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    color = if (filled) CekrekCoral else StudioSoftSurface,
                                    shape = CircleShape
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (filled) CekrekCoral else StudioBorder,
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val statusText = when {
                    lockSecondsRemaining > 0 -> stringResource(
                        R.string.admin_pin_locked,
                        lockSecondsRemaining
                    )
                    failedAttempts > 0 -> stringResource(
                        R.string.admin_pin_wrong,
                        (3 - failedAttempts).coerceAtLeast(0)
                    )
                    else -> ""
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = ErrorCoral,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.defaultMinSize(minHeight = 24.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                val isLocked = lockSecondsRemaining > 0
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowDigits.forEach { digit ->
                            PinDigitButton(
                                digit = digit,
                                enabled = !isLocked,
                                onClick = { onDigitPressed(digit) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_pin_cancel),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            color = MutedSlate
                        )
                    }
                    PinDigitButton(
                        digit = "0",
                        enabled = !isLocked,
                        onClick = { onDigitPressed("0") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { enteredPin = "" },
                        enabled = !isLocked,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_pin_clear),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            color = CekrekNavy
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StudioBorder),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = StudioPaperBg,
            contentColor = CekrekNavy,
            disabledContainerColor = StudioSoftSurface,
            disabledContentColor = MutedSlate
        ),
        modifier = modifier.defaultMinSize(minHeight = 72.dp)
    ) {
        Text(
            text = digit,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold
            )
        )
    }
}
