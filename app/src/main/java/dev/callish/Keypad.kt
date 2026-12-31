package dev.callish

import androidx.compose.ui.res.painterResource
import android.telephony.PhoneNumberUtils
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.util.Locale

private val letters = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", "")
fun formatted(number: String) = PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) ?: number

@Composable
fun Keypad(number: String, name: String?, service: Service?, loading: Boolean, access: Boolean,
           video: Boolean,
           grant: () -> Unit, edit: (String) -> Unit, call: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalView.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = (maxHeight - 148.dp).coerceIn(390.dp, 516.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom) {
            Column(Modifier.heightIn(min = 118.dp).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (number.isEmpty()) {
                    Text("Enter a number", fontSize = 27.sp, color = colors.onSurfaceVariant)
                    if (!access) TextButton(grant) { Text("Connect contacts for app calls") }
                    else Text("Hold 0 for +", Modifier.padding(top = 8.dp), color = colors.primary)
                } else {
                    val display = formatted(number)
                    Text(display, fontSize = when {
                        display.length <= 12 -> 40.sp
                        display.length <= 18 -> 30.sp
                        else -> 21.sp
                    }, fontWeight = FontWeight.Medium, maxLines = 2)
                    if (name != null) Text(name, Modifier.padding(top = 6.dp), color = colors.primary,
                        fontWeight = FontWeight.Medium, fontSize = 18.sp, maxLines = 1)
                    else if (!access) TextButton(grant) { Text("Connect contacts for internet calls") }
                }
            }
            Column(Modifier.height(height), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                repeat(4) { row ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(3) { col ->
                            val index = row * 3 + col
                            val key = "123456789*0#"[index]
                            val source = remember { MutableInteractionSource() }
                            val pressed by source.collectIsPressedAsState()
                            val scale by animateFloatAsState(if (pressed) .9f else 1f, spring(.52f), label = "Key")
                            Surface(Modifier.weight(1f).fillMaxHeight().graphicsLayer { scaleX = scale; scaleY = scale }
                                .combinedClickable(interactionSource = source, indication = ripple(),
                                    onLongClick = if (key == '0' && number.isEmpty()) ({ edit("+") }) else null,
                                    onLongClickLabel = "International prefix",
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        if (number.length < 30) edit(number + key)
                                    }),
                                shape = RoundedCornerShape(if (pressed) 24 else 50),
                                color = if (pressed) colors.primaryContainer else colors.surfaceContainer) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    Text(if (key == '*') "∗" else key.toString(), fontSize = 34.sp, lineHeight = 36.sp,
                                        fontWeight = FontWeight.Medium)
                                    if (key.isDigit()) Text(letters[index], color = colors.onSurfaceVariant,
                                        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.6.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.weight(.94f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(call, Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        enabled = service != null && !loading && number.any { it.isDigit() || it in "*#" }) {
                        Icon(painterResource(if (video) R.drawable.video else R.drawable.call), null, Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(when {
                            number.isEmpty() -> if (video) "Video call" else "Call"
                            service == null -> if (video) "No video" else "Unavailable"
                            service == Service.Mobile -> "Open phone"
                            video -> "Video via ${service.title}"
                            else -> "Call via ${service.title}"
                        },
                            fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    }
                    Box(Modifier.size(68.dp).combinedClickable(onLongClickLabel = "Clear number",
                        onLongClick = { edit("") }, onClick = { edit(number.dropLast(1)) }),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.backspace), "Delete digit", Modifier.size(28.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
