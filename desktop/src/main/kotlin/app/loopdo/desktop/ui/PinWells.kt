package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.loopdo.look.Look
import app.loopdo.look.focusRing
import app.loopdo.look.sunk
import app.loopdo.look.typingField

/** The four digits of the pin: one field drawn as four wells, a lit dot for each digit typed. */
@Composable
fun PinWells(digits: String, focus: FocusRequester, onDigits: (String) -> Unit) = BasicTextField(
    digits, { v -> onDigits(v.filter { it in '0'..'9' }.take(4)) }, Modifier.focusRequester(focus).typingField().semantics { contentDescription = "Pin, ${digits.length} of 4 digits" },
    singleLine = true, visualTransformation = PasswordVisualTransformation(), cursorBrush = SolidColor(Color.Transparent),
    decorationBox = {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(52.dp, 62.dp).sunk(10.dp).focusRing(i == digits.length, 10.dp), Alignment.Center) {
                    if (i < digits.length) Box(Modifier.size(14.dp).drawBehind { drawCircle(Look.lit.copy(alpha = .22f), size.width * .95f); drawCircle(Look.lit) })
                }
            }
        }
    },
)
