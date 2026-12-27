package io.github.alexdim06.loci.content

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import loci.quiz.pastScore
import loci.ai.DemoRooms
import loci.flow.AppEvent
import loci.flow.Screen
import loci.flow.Strings
import loci.model.Concept

/** Lantern Glass palette (docs/UX.md). */
object Pal {
    val Glass = Color(0xD9_14161C)
    val Text = Color(0xFF_F2F0EA)
    val Amber = Color(0xFF_FFB547)
    val Ok = Color(0xFF_5BD68A)
    val Bad = Color(0xFF_FF7A6B)
    val Dim = Color(0xFF_B9B6AD)
    val Groups = listOf(Color(0xFF_FFB547), Color(0xFF_4FD1C5), Color(0xFF_A78BFA), Color(0xFF_F472B6))
    fun group(g: Int) = Groups[g.coerceIn(0, Groups.lastIndex)]
}

/** Design unit: 1 "mm" is one real millimetre in the room, so sizes below read in metres/1000. */
@Composable
fun rememberMm(): Dp {
    val conv = LocalPhysicalLengthConverter.current
    return remember(conv) { conv.lengthToDp(0.001f, LengthUnit.Meters) }
}

@Composable
fun Label(text: String, mmSize: Int, color: Color = Pal.Text, weight: FontWeight = FontWeight.Normal, italic: Boolean = false,
          align: TextAlign = TextAlign.Start, maxLines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) {
    val mm = rememberMm()
    // dp -> sp: 1 sp == 1 dp at the default font scale on the headset
    Text(text, color = color, fontSize = (mm.value * mmSize).sp, fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, textAlign = align,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier, lineHeight = (mm.value * mmSize * 1.25f).sp)
}

private var pressedAt = 0L

/** The next screen puts another button in the same place, so the second half of a double press is dropped. */
@Composable
fun Btn(text: String, accent: Color = Pal.Amber, filled: Boolean = true, onClick: () -> Unit) {
    val mm = rememberMm()
    val shape = RoundedCornerShape(mm * 36)
    Box(
        Modifier.clickable { android.os.SystemClock.uptimeMillis().let { if (it - pressedAt > 500) { pressedAt = it; onClick() } } }
            .background(if (filled) accent else Color(0x33_FFFFFF), shape)
            .border(BorderStroke(mm * 3, accent), shape)
            .padding(horizontal = mm * 34, vertical = mm * 16),
        contentAlignment = Alignment.Center,
    ) { Label(text, 34, if (filled) Color(0xFF_14161C) else Pal.Text, FontWeight.SemiBold, align = TextAlign.Center) }
}

/** Screens that follow each other keep their buttons on opposite sides: a late second press must not answer the next question. */
@Composable
private fun Buttons(right: Boolean, content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(rememberMm() * 20, if (right) Alignment.End else Alignment.Start)) { content() }

@Composable
fun Glass(widthMm: Int, rim: Color = Pal.Amber, content: @Composable () -> Unit) {
    val mm = rememberMm()
    val shape = RoundedCornerShape(mm * 36)
    Column(
        Modifier.width(mm * widthMm).background(Pal.Glass, shape).border(BorderStroke(mm * 3, rim.copy(alpha = 0.6f)), shape).padding(mm * 28),
        verticalArrangement = Arrangement.spacedBy(mm * 14),
    ) { content() }
}

/** The card under an object: its [name], the [image] to remember it by, and the fact once it is [open]. [told] marks the answer of the test. */
@Composable
fun ConceptPanel(c: Concept, told: Boolean, name: Boolean, image: Boolean, open: Boolean, onTap: () -> Unit) {
    val mm = rememberMm()
    val shape = RoundedCornerShape(mm * 30)
    Column(
        Modifier.width(mm * 700).clickable(onClick = onTap).background(if (open) Pal.Glass.copy(alpha = 1f) else Pal.Glass, shape)
            .border(BorderStroke(mm * if (told) 10 else 3, if (told) Color.White else Pal.group(c.group).copy(alpha = 0.6f)), shape)
            .padding(mm * 24),
        verticalArrangement = Arrangement.spacedBy(mm * 8, Alignment.CenterVertically),
    ) {
        if (name) Label(c.title, 60, Pal.Text, FontWeight.SemiBold, maxLines = 2)
        if (open) Label(c.summary, 38, Pal.Text)
        if (image) Label(c.mnemonic, 40, Pal.Amber, italic = true, maxLines = if (open) Int.MAX_VALUE else 3)
    }
}

/** An arrow toward the next object, for everything that is behind the player. */
@Composable
private fun TurnHint(ui: LociUi) {
    if (ui.turning != 0) Label(if (ui.turning < 0) Strings.TURN_LEFT else Strings.TURN_RIGHT, 46, Pal.Ok, FontWeight.SemiBold)
}

/** How far off the player put it, written on the line that measures it. */
@Composable
fun GapLabel(ui: LociUi) {
    val l = (ui.app.screen as? Screen.Placing)?.takeIf { it.shown }?.landings?.last() ?: run { Box(Modifier.width(rememberMm() * 4).height(rememberMm() * 4)); return }
    val mm = rememberMm()
    Box(Modifier.background(Pal.Glass, RoundedCornerShape(mm * 24)).padding(horizontal = mm * 26, vertical = mm * 10)) { Label("${l.cm} cm", 64, Pal.Amber, FontWeight.SemiBold) }
}

@Composable
fun MainPanel(ui: LociUi) {
    val st = ui.app
    when (val s = st.screen) {
        is Screen.Welcome -> Glass(1000) {
            val card = Strings.ONBOARDING[s.step.coerceIn(0, 2)]
            Label(Strings.APP_NAME, 36, Pal.Amber, FontWeight.SemiBold)
            Label(card.title, 64, Pal.Text, FontWeight.SemiBold)
            Label(card.body, 38, Pal.Text)
            Label("${s.step + 1} / 3", 34, Pal.Dim)
            Row(horizontalArrangement = Arrangement.spacedBy(rememberMm() * 20)) {
                Btn(if (s.step >= 2) Strings.START else Strings.NEXT) { ui.dispatch(AppEvent.Next) }
                if (s.step == 0) Btn(Strings.TASTE, filled = false) { ui.dispatch(AppEvent.PickDemo(DemoRooms.taste)) }
                if (s.step < 2) Btn(Strings.SKIP, filled = false) { ui.dispatch(AppEvent.Skip) }
            }
        }
        Screen.Pick -> PickPanel(ui)
        is Screen.Generating -> Glass(900) {
            Label(Strings.GENERATING, 54, Pal.Amber, FontWeight.SemiBold)
            Label(s.topic, 36, Pal.Text)
            Btn("Cancel", filled = false) { ui.cancelGeneration() }
        }
        is Screen.Exploring -> Glass(1000) {
            st.notice?.let { Label(it, 34, Pal.Amber) }
            Label(s.room.title, 40, Pal.Amber, FontWeight.SemiBold)
            Label(if (s.movedCount == 0) Strings.met(ui.met.size, s.room.concepts.size) else Strings.MOVED_HINT, 38, Pal.Text)
            TurnHint(ui)
            Row(horizontalArrangement = Arrangement.spacedBy(rememberMm() * 20)) {
                Btn(Strings.START_TEST) { ui.startTest() }
                Btn(Strings.HOME, filled = false) { ui.dispatch(AppEvent.Home) }
                Btn(if (ui.voice) Strings.VOICE_OFF else Strings.VOICE_ON, filled = false) { ui.switchVoice() }
            }
            // Four buttons do not fit in one row, and Home was the one cut off.
            Row(horizontalArrangement = Arrangement.spacedBy(rememberMm() * 20)) {
                if (ui.room == RoomState.OFF || ui.room == RoomState.NONE) Btn(Strings.USE_ROOM, filled = false) { ui.room = RoomState.ASKING }
                HandsBtn(ui)
            }
            when (ui.room) {
                RoomState.SCANNING -> Strings.ROOM_SCANNING
                RoomState.ON -> if (ui.tops.isEmpty()) Strings.ROOM_ON else Strings.roomFound(ui.tops.map { it.kind })
                RoomState.REFUSED -> Strings.ROOM_REFUSED
                RoomState.NONE -> Strings.ROOM_NONE
                else -> null
            }?.let { if (ui.tops.isEmpty()) Label(it, 32, Pal.Dim) else Label(it, 40, Pal.Amber) }
            HandsHint(ui)
        }
        is Screen.WalkTest -> Glass(1200, rim = Pal.group(s.current.group)) {
            Label(Strings.questionProgress(s.index, s.questions.size, s.room.concepts.size), 38, Pal.Dim)
            if (s.room.id == "human_heart" && s.questions.size == s.room.concepts.size && s.index == 0 && s.picked == null && s.before == null) Label(Strings.HEART_STOPPED, 38, Pal.Amber)
            Label(s.current.question, 60, Pal.Text, FontWeight.SemiBold)
            if (s.picked == null) Label(Strings.POINT, 38, Pal.Dim)
            else Row(horizontalArrangement = Arrangement.spacedBy(rememberMm() * 40)) { // one line: panels are cut off at about 0.66 m
                if (s.right) Label("\u2713 " + Strings.RIGHT, 46, Pal.Ok, FontWeight.SemiBold)
                else Label(Strings.wrong(s.room.concepts.firstOrNull { it.id == s.picked }?.title), 46, Pal.Bad, FontWeight.SemiBold)
                TurnHint(ui)
            }
            Buttons(right = s.picked == null) {
                if (s.picked == null) Btn(Strings.SHOW_ME, filled = false) { ui.dispatch(AppEvent.Pick("")) } else Btn(Strings.NEXT) { ui.dispatch(AppEvent.Next) }
                Btn(Strings.HOME, filled = false) { ui.dispatch(AppEvent.Home) }
            }
        }
        is Screen.Result -> Glass(1000) {
            Label(if (s.missed.isEmpty()) Strings.ALL_AWAKE else Strings.resultTitle(s.score, s.total), 70, Pal.Amber, FontWeight.SemiBold)
            s.before?.let { Label(Strings.lastTime(it), 44, Pal.Ok, FontWeight.SemiBold) }
            Label(if (s.missed.isEmpty() && s.room.id == "human_heart") Strings.HEART_ALIVE else Strings.resultMessage(s.score, s.total), 38, Pal.Text)
            ui.waitDays?.let { Label(Strings.comeBack(it), 38, Pal.Dim) }
            if (s.missed.isNotEmpty()) Label("Still stone: " + s.missed.joinToString(", ") { it.title }, 36, Pal.Text, maxLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(rememberMm() * 20)) {
                if (s.missed.isNotEmpty()) Btn(Strings.RETRY_MISSED, Pal.Bad) { ui.dispatch(AppEvent.RetryMissed) }
                Btn(Strings.WHERE, Pal.Ok) { ui.startPlacing() }
                Btn(Strings.HOME, filled = false) { ui.dispatch(AppEvent.Home) }
            }
        }
        is Screen.Placing -> Glass(1000) {
            val c = s.current
            if (c == null) {
                Label(Strings.placedTitle(s.landings), 70, Pal.Amber, FontWeight.SemiBold)
                Label(Strings.placedMessage(s.landings), 38, Pal.Text)
                Btn(Strings.HOME) { ui.dispatch(AppEvent.Home) }
            } else {
                Label("${Strings.WHERE}   ${s.index + 1} / ${s.items.size}", 38, Pal.Dim)
                if (s.shown) Label(Strings.landed(s.landings.last()), 60, s.landings.last().let { if (!it.right) Pal.Bad else if (it.cm <= 25) Pal.Ok else Pal.Amber }, FontWeight.SemiBold)
                else Label(Strings.WHERE_HINT, 54, Pal.Text, FontWeight.SemiBold)
                TurnHint(ui)
                Buttons(right = s.shown) {
                    if (s.shown) Btn(Strings.NEXT) { ui.dispatch(AppEvent.Next) }
                    else Btn(Strings.PLACE) { ui.place() }
                    if (!s.shown) HandsBtn(ui)
                    Btn(Strings.HOME, filled = false) { ui.dispatch(AppEvent.Home) }
                }
                if (!s.shown) HandsHint(ui)
            }
        }
    }
}

@Composable
private fun PickPanel(ui: LociUi) {
    val mm = rememberMm()
    val recall = ui.recall
    Glass(1200) {
        (ui.app.notice ?: ui.localNotice)?.let { Label(it, 34, Pal.Amber) }
        if (ui.settingsOpen) {
            SettingsBlock(ui)
            return@Glass
        }
        recall?.let { w ->
            Label(Strings.RECALL_SECTION, 34, Pal.Dim)
            Btn(Strings.recall(w.room.title, pastScore(w, System.currentTimeMillis())), Pal.Ok) { ui.walkAgain(w) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(mm * 40), verticalAlignment = Alignment.CenterVertically) {
            Label(Strings.PICK_TITLE, 60, Pal.Amber, FontWeight.SemiBold)
            Btn(Strings.USE_OWN_KEY, filled = false) { ui.settingsOpen = true }
        }
        // Panels are cut off at about 1.2 x 0.66 m, so the walk-again button takes the place of this line.
        if (recall == null) Label(Strings.DEMO_SECTION, 34, Pal.Dim)
        ui.demos.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(mm * 20)) {
                pair.forEach { r -> Btn(r.title) { ui.dispatch(AppEvent.PickDemo(r)) } }
            }
        }
    }
}

@Composable
private fun SettingsBlock(ui: LociUi) {
    val mm = rememberMm()
    var key by remember { mutableStateOf(ui.savedKey) }
    var topic by remember { mutableStateOf("") }
    if (!ui.app.hasKey) Label(Strings.LIVE_DISABLED, 32, Pal.Dim, maxLines = 3)
    Field(key, "Paste your Groq or Gemini key (stays on this device)", secret = true) { key = it }
    Row(horizontalArrangement = Arrangement.spacedBy(mm * 12)) {
        Btn("Save key") { ui.saveKey(key) }
        Btn("Clear key", filled = false) { key = ""; ui.saveKey("") }
        Btn("Close", filled = false) { ui.settingsOpen = false }
    }
    if (ui.app.hasKey) {
        Row(horizontalArrangement = Arrangement.spacedBy(mm * 12), verticalAlignment = Alignment.CenterVertically) {
            Field(topic, Strings.TOPIC_HINT, modifier = Modifier.weight(1f)) { topic = it }
            Btn("Build room") { ui.generate(topic) }
        }
    }
}

@Composable
private fun Field(value: String, hint: String, secret: Boolean = false, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    val mm = rememberMm()
    val shape = RoundedCornerShape(mm * 20)
    Box(modifier.background(Color(0x33_FFFFFF), shape).border(BorderStroke(mm * 2, Pal.Dim), shape).padding(mm * 16)) {
        if (value.isEmpty()) Label(hint, 32, Pal.Dim)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = Pal.Text, fontSize = (mm.value * 32).sp),
            cursorBrush = SolidColor(Pal.Amber),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HandsBtn(ui: LociUi) {
    if (ui.hands == HandsState.OFF) Btn(Strings.USE_HANDS, filled = false) { ui.hands = HandsState.ASKING }
}

@Composable
private fun HandsHint(ui: LociUi) {
    if (ui.hands == HandsState.ON) Label(Strings.HANDS_ON, 32, Pal.Dim)
    if (ui.hands == HandsState.REFUSED) Label(Strings.HANDS_REFUSED, 32, Pal.Dim)
}
