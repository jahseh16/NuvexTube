package app.tubehaus.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.DpOffset
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

// NuvexTube's glass look (Settings → Appearance & Glass): a deep black page lit by two soft lights in the
// accent colour, and translucent cards, bars and dialogs with a thin edge of light over it. With the glass
// switch off the same shapes are solid dark cards; the accent stays.

/** the default accent: Nuvex purple */
val NuvexPurple = Color(0xFF8B5CF6)
/** the deep black under the ambient lights */
val NuvexBase = Color(0xFF07080C)
/** a glass card: dark and translucent, so the lights behind show through */
val GlassTint = Color(0xB310121A)
/** the same card with the glass switched off */
val GlassSolid = Color(0xFF12141D)
/** cards and rows */
val GlassCardShape = RoundedCornerShape(16.dp)
/** dialogs, floating bars, banners */
val GlassFloatShape = RoundedCornerShape(22.dp)

/** bottom sheets: the dialogs' 22 dp corners on top */
val GlassSheetShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)

/**
 * The page the glass bars blur (Haze): the phone's shell marks its pages as the source; the top bar, the
 * tab bar and the mini player draw them blurred behind their tint. Null: no blur here (a TV, the computer).
 */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * Pages that run under the glass bars (Home, Settings on a phone): how much of their top and bottom the
 * bars cover. Their lists keep their first and last rows clear of them with it ([barPadding]); zero elsewhere.
 */
val LocalBarPadding = compositionLocalOf { PaddingValues(0.dp) }

/** Home's video cards on a phone ([feedCard]) */
val LocalFeedCards = compositionLocalOf { false }
val FeedCardShape = RoundedCornerShape(16.dp)
private val FeedCardFill = Color(0xFF11131C)
private val FeedCardEdge = Color.White.copy(alpha = 0.08f)

/** a video of Home's feed as a card: 16 dp corners, a subtle dark fill, a fine edge, 8 dp between cards */
@Composable
fun Modifier.feedCard(): Modifier {
    val dark = darkPage
    return padding(horizontal = 12.dp, vertical = 6.dp).clip(FeedCardShape)
        .background(if (dark) FeedCardFill else Color.White)
        .border(1.dp, if (dark) FeedCardEdge else Color.Black.copy(alpha = 0.08f), FeedCardShape)
}

/** the palette in Settings, in its order: ARGB and name */
val ACCENTS: List<Pair<Long, String>> = listOf(
    0xFF8B5CF6 to "Purple",
    0xFF06B6D4 to "Cyan",
    0xFFEC4899 to "Pink",
    0xFF10B981 to "Green",
    0xFFF59E0B to "Orange",
    0xFFF8FAFC to "White",
)

/**
 * The look the whole app follows, set from Settings by App() (and read anywhere, also outside of
 * composition, e.g. by highlighted text). Snapshot state: everything drawn with it redraws when it changes.
 */
object NuvexLook {
    var accent by mutableStateOf(NuvexPurple)
    var glass by mutableStateOf(true)
}

/** text and icons drawn on the accent: dark on the white one, white on the others */
fun onAccent(c: Color): Color = if (c.luminance() > 0.6f) Color(0xFF0A0B10) else Color.White

private val darkPage: Boolean
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** a card's fill: glass, or solid with the glass switched off */
val glassFill: Color
    @Composable @ReadOnlyComposable get() = when {
        NuvexLook.glass && darkPage -> GlassTint
        NuvexLook.glass -> Color(0xB8FFFFFF)
        darkPage -> GlassSolid
        else -> Color(0xFFF2F3F5)
    }

/** a dialog's fill: as a card's, but nearly opaque, as it sits over a busy page */
val glassDialogFill: Color
    @Composable @ReadOnlyComposable get() = when {
        NuvexLook.glass && darkPage -> Color(0xE6141621)
        NuvexLook.glass -> Color(0xF2FFFFFF)
        darkPage -> GlassSolid
        else -> Color.White
    }

/** the 1 dp edge: soft white blended into the accent (glass), or a faint accent line (solid) */
val glassEdge: Brush
    @Composable @ReadOnlyComposable get() = edgeBrush(NuvexLook.accent, NuvexLook.glass, darkPage)

/** the last edge made: every card and row of a page shares it, instead of making its own each time it is drawn */
private var edgeKey: Triple<Color, Boolean, Boolean>? = null
private var edgeMade: Brush = SolidColor(Color.Transparent)

private fun edgeBrush(a: Color, glass: Boolean, dark: Boolean): Brush {
    val k = Triple(a, glass, dark)
    if (k == edgeKey) return edgeMade
    val edge = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    edgeMade = if (glass) Brush.linearGradient(
        listOf(edge, lerp(edge, a, 0.55f).copy(alpha = 0.34f), edge.copy(alpha = edge.alpha * 0.35f)),
    ) else SolidColor(a.copy(alpha = 0.18f))
    edgeKey = k
    return edgeMade
}

/** a glass surface: [shape]'s corners, the fill and the edge of light */
@Composable
fun Modifier.nuvexGlass(shape: Shape = GlassCardShape, fill: Color = Color.Unspecified, edge: Dp = 1.dp): Modifier =
    clip(shape).background(fill.takeOrElse { glassFill }, shape).border(edge, glassEdge, shape)

/** a box made of glass: cards and rows 16 dp, floating things 22 dp ([GlassFloatShape]) */
@Composable
fun NuvexGlass(modifier: Modifier = Modifier, shape: Shape = GlassCardShape, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.nuvexGlass(shape), content = content)
}

/** the blur behind the glass bars: 20 dp, a dark translucent tint over it (light on the light theme) */
@Composable
fun glassHazeStyle(): HazeStyle {
    val dark = darkPage
    // opaque under the blur: the sharp page under the bar is covered, only its blurred copy shows
    val bg = MaterialTheme.colorScheme.background
    return remember(dark, bg) {
        HazeStyle(
            backgroundColor = bg,
            tints = listOf(HazeTint(if (dark) Color(0x9910121A) else Color(0xA6FFFFFF))),
            blurRadius = 20.dp,
            noiseFactor = 0.04f,
            // no blur on this device (Android 11 and older): nearly solid, so what is under stays out of the way
            fallbackTint = HazeTint(if (dark) Color(0xF010121A) else Color(0xF2FFFFFF)),
        )
    }
}

/**
 * A floating glass bar (the tab bar, the mini player) or, with [RectangleShape], the top bar: the page
 * blurred behind it for real (Haze) and the edge of light. With the glass off, or where nothing is blurred
 * (no [LocalHaze]), the plain glass card in [fill].
 */
@Composable
fun Modifier.glassBar(shape: Shape = GlassFloatShape, fill: Color = Color.Unspecified, edge: Boolean = true): Modifier {
    val haze = LocalHaze.current
    if (haze == null || !NuvexLook.glass) {
        return if (shape == RectangleShape) background(if (NuvexLook.glass) Color.Transparent else MaterialTheme.colorScheme.background)
        else nuvexGlass(shape, fill)
    }
    val m = clip(shape).hazeEffect(haze, glassHazeStyle())
    return if (edge) m.border(1.dp, glassEdge, shape) else m
}

/** a list's padding on a page that runs under the bars: [extra] plus what the bars cover */
@Composable
fun barPadding(start: Dp = 0.dp, top: Dp = 0.dp, end: Dp = 0.dp, bottom: Dp = 0.dp): PaddingValues {
    val b = LocalBarPadding.current
    return PaddingValues(start = start, end = end, top = top + b.calculateTopPadding(), bottom = bottom + b.calculateBottomPadding())
}

/** sheets and menus: glass over the blurred page; nearly solid where the window behind can't be blurred */
val glassSheetFill: Color
    @Composable @ReadOnlyComposable get() {
        val blur = NuvexLook.glass && LocalPlatform.current.windowBlur
        return when {
            darkPage && blur -> Color(0xD912141D)
            darkPage -> if (NuvexLook.glass) Color(0xF5141621) else GlassSolid
            blur -> Color(0xE0FFFFFF)
            else -> Color(0xFAFFFFFF)
        }
    }

/**
 * Material's bottom sheet in glass: the dialogs' 22 dp corners, a fill that keeps the text readable and
 * (Android 12+) the page behind it blurred. Every sheet of the app comes through here, like [AlertDialog].
 */
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shape: Shape = GlassSheetShape,
    containerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalPlatform.current.dialogBackdrop
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor.takeOrElse { glassSheetFill },
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = if (NuvexLook.glass && LocalPlatform.current.windowBlur) 0.22f else 0.4f),
    ) {
        backdrop?.invoke()
        content()
    }
}

/** Material's menu in glass: 16 dp corners, the edge of light, and (Android 12+) the page behind blurred */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    containerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalPlatform.current.dialogBackdrop
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        shape = GlassCardShape,
        containerColor = containerColor.takeOrElse { glassSheetFill },
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, glassEdge),
    ) {
        backdrop?.invoke()
        content()
    }
}

/**
 * The page under everything: the theme's background (NuvexTube's deep black in dark themes) with two
 * soft radial lights in the accent colour, top left and lower right, for the glass to catch.
 */
@Composable
fun Modifier.ambientBackground(): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = darkPage
    val light by animateColorAsState(NuvexLook.accent, tween(450), label = "ambient")
    val a = if (dark) 0.22f else 0.12f
    // the lights' colour stops made once per colour (not in every frame drawn); the brushes once per size,
    // in drawWithCache, so scrolling over them redraws nothing but the pixels
    val stops = remember(light, a) {
        arrayOf(0f to light.copy(alpha = a), 0.45f to light.copy(alpha = a * 0.45f), 1f to Color.Transparent) to
            arrayOf(0f to light.copy(alpha = a * 0.85f), 0.45f to light.copy(alpha = a * 0.38f), 1f to Color.Transparent)
    }
    return background(c.background).drawWithCache {
        val r = size.maxDimension
        val one = Brush.radialGradient(*stops.first, center = Offset(size.width * 0.08f, size.height * 0.04f), radius = r * 0.62f)
        val two = Brush.radialGradient(*stops.second, center = Offset(size.width * 0.98f, size.height * 0.76f), radius = r * 0.56f)
        onDrawBehind {
            drawRect(one)
            drawRect(two)
        }
    }
}

@Composable
fun AmbientBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.ambientBackground(), content = content)
}

/** the app's messages ("Saved to Watch later", ...): a floating glass banner */
@Composable
fun GlassSnackbar(data: SnackbarData) {
    val ink = MaterialTheme.colorScheme.onSurface
    Snackbar(
        data,
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).nuvexGlass(GlassFloatShape, glassDialogFill),
        shape = GlassFloatShape,
        containerColor = Color.Transparent,
        contentColor = ink,
        actionColor = if (NuvexLook.accent.luminance() > 0.6f && !darkPage) ink else NuvexLook.accent,
        dismissActionContentColor = ink,
    )
}

/**
 * Material's AlertDialog in glass: 22 dp corners, the glass fill and edge, and (Android 12+) the page
 * behind it blurred. Every dialog of the app comes through here (the screens call AlertDialog of this package).
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = GlassFloatShape,
    containerColor: Color = Color.Unspecified,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = 0.dp,
) {
    val backdrop = LocalPlatform.current.dialogBackdrop
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        // the blur behind is set from inside the dialog's own window; it draws nothing
        confirmButton = { backdrop?.invoke(); confirmButton() },
        modifier = modifier.border(1.dp, glassEdge, shape),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor.takeOrElse { glassDialogFill },
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
    )
}

/**
 * Settings → Appearance & Glass: the accent colours as circles in a row, the chosen one ringed and
 * ticked, with a live preview of a glass card over the ambient lights above them.
 */
@Composable
fun AccentPalette(selected: Long, glass: Boolean, pick: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(tr("Accent colour"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
        Text(tr("The app's accent and the ambient lights behind the glass"), fontSize = 13.sp, lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 3.dp))
        GlassPreview(glass, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((argb, name) in ACCENTS) {
                val c = Color(argb)
                val on = argb == selected
                val ring by animateDpAsState(if (on) 2.5.dp else 1.dp, tween(Motion.SHORT), label = "ring")
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.RadioButton, onClickLabel = tr(name)) { pick(argb) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(46.dp).border(ring, if (on) c else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), CircleShape)
                            .padding(5.dp).clip(CircleShape).background(c),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Sym.Check.fill, null, Modifier.size(20.dp), tint = onAccent(c))
                    }
                    Text(tr(name), fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** a small piece of the app as it will look: the lights, a glass card, a switch and a progress bar in the accent */
@Composable
private fun GlassPreview(glass: Boolean, modifier: Modifier) {
    val a by animateColorAsState(NuvexLook.accent, tween(300), label = "preview")
    AmbientBackground(modifier.fillMaxWidth().height(118.dp).clip(GlassCardShape).border(1.dp, MaterialTheme.colorScheme.outline, GlassCardShape)) {
        NuvexGlass(Modifier.align(Alignment.Center).padding(horizontal = 18.dp).fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(a), contentAlignment = Alignment.Center) {
                        Icon(Sym.PlayArrow.fill, null, Modifier.size(20.dp), tint = onAccent(a))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("NuvexTube", style = MaterialTheme.typography.titleSmall)
                        Text(tr(if (glass) "Glass" else "Solid"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // a switch that is on
                    Box(Modifier.width(40.dp).height(22.dp).clip(CircleShape).background(a).padding(3.dp), contentAlignment = Alignment.CenterEnd) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(onAccent(a)))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))) {
                    Box(Modifier.fillMaxWidth(0.62f).height(4.dp).clip(CircleShape).background(a))
                }
            }
        }
    }
}
