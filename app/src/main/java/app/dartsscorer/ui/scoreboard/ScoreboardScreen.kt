package app.dartsscorer.ui.scoreboard

import android.animation.ValueAnimator
import android.content.res.Resources
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import app.dartsscorer.R
import app.dartsscorer.ui.visit.shortName
import app.dartsscorer.ui.visit.spokenName
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.roundToInt

/** The Scoreboard's layout (`phase-T.md` §2): the drawn Board on the left, the Visit Score and its rows on the right. */
@Composable
fun ScoreboardScreen(
    state: ScoreboardState,
    clock: IdleClock,
    timing: IdleTiming,
    showSafeArea: Boolean,
    keepScreenOn: (Boolean) -> Unit,
) {
    val outer = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(outer.density, 1f)) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            val sizes = ScoreboardSizes.of(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val (stage, move) = idleOf(clock, timing, keepScreenOn)
            val shownFirst = remember { state }
            val summary = LocalResources.current.summary(state)
            Box(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = summary }) {
                if (stage == IdleStage.Sleep) {
                    Sleeping(state, sizes, move)
                } else {
                    val (dx, dy) = if (stage == IdleStage.Rest) restShift(move, sizes.shift) else 0f to 0f
                    Awake(state, state != shownFirst, sizes, stage == IdleStage.Rest, Offset(dx, dy))
                }
                if (showSafeArea) SafeArea(sizes.safe)
            }
        }
    }
}

/** The idle stage and move, logged as they change, on the Scoreboard's own clock rather than its frames. */
@Composable
private fun idleOf(
    clock: IdleClock,
    timing: IdleTiming,
    keepScreenOn: (Boolean) -> Unit,
): Pair<IdleStage, Long> {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val keep by rememberUpdatedState(keepScreenOn)
    LaunchedEffect(clock, timing) {
        var logged: IdleStage? = null
        while (true) {
            now = SystemClock.elapsedRealtime()
            val stage = clock.stage(now, timing)
            if (stage != logged) {
                Log.i(SCOREBOARD_TAG, "Stage: $stage")
                keep(stage.keepsScreenOn)
                logged = stage
            }
            delay(clock.untilNextChange(now, timing))
        }
    }
    return clock.stage(now, timing) to clock.move(now, timing)
}

@Composable
private fun Awake(
    state: ScoreboardState,
    arrived: Boolean,
    sizes: ScoreboardSizes,
    resting: Boolean,
    shift: Offset,
) {
    val density = LocalDensity.current
    val darts = (state as? ScoreboardState.Result)?.darts.orEmpty()
    val scale = scaleIn(state, arrived)
    with(density) {
        ScoreboardBoard(
            darts,
            sizes,
            resting,
            Modifier
                .offset { (sizes.board.topLeft + shift).round() }
                .size(sizes.board.width.toDp()),
        )
        Column(
            modifier =
                Modifier
                    .offset { (sizes.column.topLeft + shift).round() }
                    .size(sizes.column.width.toDp(), sizes.column.height.toDp())
                    .scale(scale),
            verticalArrangement = Arrangement.Center,
        ) {
            when (state) {
                ScoreboardState.Ready -> Line(stringResource(R.string.scoreboard_ready), sizes.row, resting)
                is ScoreboardState.Taking ->
                    Line(stringResource(R.string.visit_taking_photo), sizes.row, resting)
                ScoreboardState.Reading -> {
                    Line(stringResource(R.string.visit_reading), sizes.row, resting)
                    Spacer(Modifier.height(sizes.steps.base.toDp()))
                    ReadingSquares(sizes)
                }
                ScoreboardState.NoBoard -> {
                    Line(stringResource(R.string.visit_no_board_title), sizes.row, resting, FontWeight.Bold)
                    Spacer(Modifier.height(sizes.steps.tight.toDp()))
                    Line(stringResource(R.string.visit_take_another), sizes.note, resting, secondary = true)
                }
                is ScoreboardState.Result -> Result(state, sizes, resting)
            }
        }
    }
}

@Composable
private fun Result(
    state: ScoreboardState.Result,
    sizes: ScoreboardSizes,
    resting: Boolean,
) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    with(density) {
        Line(stringResource(R.string.visit_score_label), sizes.label, resting, secondary = true)
        Spacer(Modifier.height(sizes.steps.tight.toDp()))
        Text(
            "${state.score}",
            style =
                TextStyle(
                    fontSize = sizes.score.toSp(),
                    lineHeight = (sizes.score * ScoreboardSizes.SCORE_LINE).toSp(),
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            color = ink(resting),
            maxLines = 1,
        )
        Spacer(Modifier.height(sizes.steps.tight.toDp()))
        val unsure = state.darts.filter { it.unsure }
        if (state.noDartsFound) {
            Line(stringResource(R.string.visit_no_darts), sizes.row, resting)
            return
        }
        val row = sizes.rowFor(state.darts.size, unsure.size)
        state.darts.forEach { dart ->
            Row(horizontalArrangement = Arrangement.spacedBy(sizes.steps.base.toDp())) {
                val score =
                    resources.shortName(dart.score).let {
                        if (dart.unsure) resources.getString(R.string.scoreboard_unsure_score, it) else it
                    }
                Cell("${dart.number}", row * ScoreboardSizes.NUMBER_EM, row, resting, TextAlign.Start)
                Cell(score, row * ScoreboardSizes.SCORE_EM, row, resting, TextAlign.Start)
                Cell("${dart.score.value}", row * ScoreboardSizes.VALUE_EM, row, resting, TextAlign.End)
            }
        }
        Spacer(Modifier.height(sizes.steps.tight.toDp()))
        if (state.enteredByHand) {
            Line(stringResource(R.string.visit_entered_by_hand), sizes.note, resting, secondary = true)
        } else {
            unsure.forEach { Line(stringResource(R.string.visit_check_dart, it.number), sizes.note, resting) }
        }
    }
}

@Composable
private fun Cell(
    text: String,
    width: Float,
    size: Float,
    resting: Boolean,
    align: TextAlign,
) {
    with(LocalDensity.current) {
        Text(
            text,
            modifier = Modifier.width(width.toDp()),
            style =
                TextStyle(
                    fontSize = size.toSp(),
                    lineHeight = (size * ScoreboardSizes.TEXT_LINE).toSp(),
                    fontFeatureSettings = "tnum",
                    textAlign = align,
                ),
            color = ink(resting),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Line(
    text: String,
    size: Float,
    resting: Boolean,
    weight: FontWeight? = null,
    secondary: Boolean = false,
) {
    with(LocalDensity.current) {
        Text(
            text,
            style =
                TextStyle(
                    fontSize = size.toSp(),
                    lineHeight = (size * ScoreboardSizes.TEXT_LINE).toSp(),
                    fontWeight = weight,
                ),
            color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else ink(resting),
        )
    }
}

@Composable
private fun ink(resting: Boolean): Color =
    if (resting) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface

/** Three squares stepping in turn; still with animations off. */
@Composable
private fun ReadingSquares(sizes: ScoreboardSizes) {
    val colors = MaterialTheme.colorScheme
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    val step =
        if (animated) {
            val transition = rememberInfiniteTransition(label = "reading")
            val value by transition.animateFloat(
                0f,
                3f,
                infiniteRepeatable(tween(READING_STEP_MS * 3, easing = LinearEasing), RepeatMode.Restart),
                label = "step",
            )
            value.toInt().coerceAtMost(2)
        } else {
            -1
        }
    val square = sizes.note
    val gap = sizes.steps.tight
    with(LocalDensity.current) {
        Canvas(Modifier.size((3 * square + 2 * gap).toDp(), square.toDp())) {
            repeat(3) { i ->
                drawRect(
                    if (i == step) colors.primary else colors.outlineVariant,
                    Offset(i * (square + gap), 0f),
                    Size(square, square),
                )
            }
        }
    }
}

/**
 * A short scale-in when a result arrives, a cut with animations off. Not for the result a new
 * Presentation opens on ([arrived] false), so a rotation does not replay it.
 */
@Composable
private fun scaleIn(
    state: ScoreboardState,
    arrived: Boolean,
): Float {
    val arriving = state is ScoreboardState.Result
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    val scale = remember(arriving) { Animatable(if (arriving && arrived && animated) SCALE_FROM else 1f) }
    LaunchedEffect(scale) { scale.animateTo(1f, tween(SCALE_MS)) }
    return scale.value
}

@Composable
private fun Sleeping(
    state: ScoreboardState,
    sizes: ScoreboardSizes,
    move: Long,
) {
    val context = LocalContext.current
    val line =
        when (state) {
            is ScoreboardState.Result ->
                stringResource(
                    R.string.hub_last_visit,
                    state.score,
                    DateFormat.getTimeFormat(context).format(Date(state.readAt)),
                )
            ScoreboardState.NoBoard -> stringResource(R.string.visit_no_board_title)
            else -> stringResource(R.string.scoreboard_ready)
        }
    val (horizontal, vertical) = sleepSpot(move)
    with(LocalDensity.current) {
        Box(
            modifier =
                Modifier
                    .offset { sizes.safe.topLeft.round() }
                    .size(sizes.safe.width.toDp(), sizes.safe.height.toDp()),
            contentAlignment = BiasAlignment(horizontal, vertical),
        ) {
            Text(
                line,
                style = TextStyle(fontSize = sizes.smallest.toSp()),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SafeArea(safe: Rect) {
    with(LocalDensity.current) {
        Box(
            Modifier
                .offset { safe.topLeft.round() }
                .size(safe.width.toDp(), safe.height.toDp())
                .border(1.toDp(), MaterialTheme.colorScheme.outline),
        )
    }
}

private fun Offset.round() = IntOffset(x.roundToInt(), y.roundToInt())

/** The Board as one node: the Visit's spoken summary, read nowhere but by a reader that reaches the Second screen. */
private fun Resources.summary(state: ScoreboardState): String =
    when (state) {
        ScoreboardState.Ready -> getString(R.string.scoreboard_ready)
        is ScoreboardState.Taking -> getString(R.string.visit_taking_photo)
        ScoreboardState.Reading -> getString(R.string.visit_reading)
        ScoreboardState.NoBoard -> getString(R.string.visit_no_board_title)
        is ScoreboardState.Result -> {
            val darts =
                if (state.noDartsFound) {
                    getString(R.string.visit_summary_no_darts)
                } else {
                    val spoken = state.darts.joinToString(", ") { spokenName(it.score) }
                    getQuantityString(R.plurals.visit_summary_darts, state.darts.size, state.darts.size, spoken)
                }
            "${getString(R.string.visit_summary_score, state.score)} $darts"
        }
    }

const val SCOREBOARD_TAG = "Scoreboard"
private const val READING_STEP_MS = 400
private const val SCALE_MS = 180
private const val SCALE_FROM = 0.92f
