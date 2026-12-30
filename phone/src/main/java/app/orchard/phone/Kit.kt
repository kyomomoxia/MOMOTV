package app.orchard.phone

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The app's colours: MOMOTV's coral over a quiet ground, light or dark with the phone. */
class Look(dark: Boolean) {
    val ground = if (dark) Color(0xFF0F0E14) else Color(0xFFF5F4F8)
    val card = if (dark) Color(0xFF1C1A23) else Color.White
    val ink = if (dark) Color(0xFFF4F2F7) else Color(0xFF1B1920)
    val soft = if (dark) Color(0xFFA7A2B3) else Color(0xFF6B6675)
    val line = if (dark) Color(0x1FFFFFFF) else Color(0x141B1920)
    val accent = if (dark) Color(0xFFFF8A94) else Color(0xFFD9405A)
    val good = if (dark) Color(0xFF52D08A) else Color(0xFF14804A)
    val warn = if (dark) Color(0xFFFFB35C) else Color(0xFF9A5A00)
    /** Under white text: deep enough to read it by. */
    val brush = Brush.linearGradient(listOf(Color(0xFFE8623F), Color(0xFFD9405A), Color(0xFFA63C93)))
}

@Composable fun look(): Look { val dark = isSystemInDarkTheme(); return remember(dark) { Look(dark) } }

@Composable
fun Say(text: String, modifier: Modifier = Modifier, size: Int = 16, color: Color = look().ink, bold: Boolean = false, lines: Int = Int.MAX_VALUE) = BasicText(
    text, modifier, maxLines = lines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    style = TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.42f).sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
)

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(look().card), content = content)

/** Pressable, giving a little under the finger. */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "tap")
    return graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (pressed) 0.85f else 1f }.clickable(source, null, role = Role.Button, onClick = onClick)
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, quiet: Boolean = false, onClick: () -> Unit) {
    val l = look()
    Box(
        modifier.fillMaxWidth().tap(onClick).clip(RoundedCornerShape(18.dp))
            .then(if (quiet) Modifier.background(l.line) else Modifier.background(l.brush)).heightIn(min = 54.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Say(text, size = 17, color = if (quiet) l.ink else Color.White, bold = true) }
}

@Composable
fun ActionRow(icon: Icon, title: String, text: String, onClick: () -> Unit) {
    val l = look()
    Row(Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(icon, l.accent, Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Say(title, size = 17, bold = true)
            Say(text, size = 14, color = l.soft)
        }
        Spacer(Modifier.width(10.dp))
        Glyph(Icon.Next, l.soft, Modifier.size(16.dp))
    }
}

@Composable
fun Tag(text: String, color: Color) = Box(Modifier.clip(CircleShape).background(color.copy(alpha = 0.13f)).padding(horizontal = 9.dp, vertical = 2.dp)) { Say(text, size = 13, color = color) }

@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier) {
    val l = look()
    Box(
        modifier.fillMaxWidth().padding(vertical = 2.dp).height(5.dp).drawBehind {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(l.line, cornerRadius = r)
            if (fraction > 0f) drawRoundRect(l.accent, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = r)
        },
    )
}

enum class Icon { Tv, Install, Box, Tune, Next, Back, Check, Cross }

/** Line icons, drawn on a 24-wide grid. */
@Composable
fun Glyph(icon: Icon, color: Color, modifier: Modifier = Modifier) = Box(modifier.drawBehind { glyph(icon, color) })

private fun DrawScope.glyph(icon: Icon, color: Color) {
    val u = size.width / 24f
    val pen = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u) }, color, style = pen)
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u), style = pen)
    when (icon) {
        Icon.Tv -> { rect(2.5f, 4.5f, 19f, 12.5f, 2.8f); line(8f, 20.5f, 16f, 20.5f) }
        Icon.Install -> { line(12f, 3.5f, 12f, 14f); line(7.5f, 10f, 12f, 14.5f, 16.5f, 10f); line(4f, 16f, 4f, 20.5f, 20f, 20.5f, 20f, 16f) }
        Icon.Box -> { line(12f, 2.8f, 20.5f, 7.3f, 20.5f, 16.7f, 12f, 21.2f, 3.5f, 16.7f, 3.5f, 7.3f, 12f, 2.8f); line(3.8f, 7.5f, 12f, 12f, 20.2f, 7.5f); line(12f, 12f, 12f, 21f) }
        Icon.Tune -> { line(3.5f, 7.5f, 11f, 7.5f); line(17f, 7.5f, 20.5f, 7.5f); drawCircle(color, 2.7f * u, Offset(14f * u, 7.5f * u), style = pen); line(3.5f, 16.5f, 6.5f, 16.5f); line(12.5f, 16.5f, 20.5f, 16.5f); drawCircle(color, 2.7f * u, Offset(9.5f * u, 16.5f * u), style = pen) }
        Icon.Next -> line(9f, 4f, 17f, 12f, 9f, 20f)
        Icon.Back -> line(15f, 4f, 7f, 12f, 15f, 20f)
        Icon.Check -> line(4.5f, 12.5f, 9.8f, 17.8f, 19.5f, 7f)
        Icon.Cross -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
    }
}

internal fun Modifier.semantics(label: String): Modifier = semantics(mergeDescendants = true) { contentDescription = label }

internal fun Modifier.turned(open: Boolean): Modifier = graphicsLayer { rotationZ = if (open) 90f else 0f }
