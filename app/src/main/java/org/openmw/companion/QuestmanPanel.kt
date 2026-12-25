package org.openmw.companion

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.openmw.ui.theme.MwBone
import org.openmw.ui.theme.MwBoneDim
import org.openmw.ui.theme.MwBronze
import org.openmw.ui.theme.MwBronzeDark
import org.openmw.ui.theme.MwBronzeLight
import org.openmw.ui.theme.MwSlotWorn
import org.openmw.ui.theme.MwStoneDark
import org.openmw.ui.theme.MwStonePanel

/** Shared by the two activities. Native menus retain their own controller handling. */
internal object QuestmanBack {
    var onBack: (() -> Unit)? = null
    private var consumedKey: Int? = null

    fun handle(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_BUTTON_B && code != KeyEvent.KEYCODE_BACK) return false
        if (consumedKey == code) {
            if (event.action == KeyEvent.ACTION_UP) consumedKey = null
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0 || !RgdsControls.gameplay) return false
        val callback = onBack ?: return false
        consumedKey = code
        callback()
        return true
    }
}

private enum class QuestmanSection(val label: String, val wireName: String) {
    Quests("Quests", "quests"), Journal("Journal", "feed"), Notes("Notes", "notes")
}

private const val MIDDLE_DOT = "·"
private val CardShape = RoundedCornerShape(3.dp)

@Composable
internal fun QuestmanPanel(
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    fallback: @Composable () -> Unit
) {
    val saveId by GameStateRepository.saveId.collectAsState()
    val pages by QuestmanRepository.pages.collectAsState()
    val loading by QuestmanRepository.loading.collectAsState()

    var section by remember(saveId) { mutableStateOf(QuestmanSection.Quests) }
    var selected by remember(saveId) { mutableStateOf<QuestmanQuest?>(null) }
    var limit by remember(saveId) { mutableIntStateOf(QuestmanRepository.PageSize) }
    var showAll by remember(saveId) { mutableStateOf(false) }
    var fallbackOpen by remember(saveId) { mutableStateOf(false) }
    var slowRequest by remember { mutableStateOf(false) }
    var timedOut by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var refreshData by remember { mutableStateOf(true) }
    var pinChange by remember(saveId) { mutableStateOf<QuestmanQuest?>(null) }
    val pageKind = if (selected != null) "detail" else section.wireName
    val pageKey = QuestmanRepository.key(pageKind, selected?.id)
    val current = pages[pageKey]

    // One list state per view, kept while that view is not on screen, so coming back from a quest
    // or another tab returns to the same place in the list.
    val listStates = remember(saveId) { mutableMapOf<String, LazyListState>() }
    val listState = listStates.getOrPut(pageKey) { LazyListState() }

    LaunchedEffect(saveId, pageKey, limit, refresh) {
        slowRequest = false
        timedOut = false
        val pin = pinChange
        QuestmanRepository.request(
            pageKind, limit, pin?.id ?: selected?.id, pinned = pin?.let { !it.pinned }, refresh = refreshData
        )
        pinChange = null
        refreshData = false
        delay(5000)
        if (!QuestmanRepository.loading.value) return@LaunchedEffect
        slowRequest = true
        delay(25000)
        if (QuestmanRepository.loading.value) timedOut = true
    }
    val back by rememberUpdatedState<() -> Unit> {
        when {
            fallbackOpen -> fallbackOpen = false
            selected == null -> onClose()
            else -> {
                selected = null
                limit = QuestmanRepository.PageSize
            }
        }
    }
    DisposableEffect(Unit) {
        QuestmanBack.onBack = { back() }
        onDispose {
            QuestmanBack.onBack = null
            QuestmanRepository.clear()
        }
    }

    if (fallbackOpen) {
        fallback()
        return
    }

    Column(
        modifier.fillMaxSize().background(MwStoneDark).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            QuestmanButton(if (selected == null) "Close" else "Back", onClick = back)
            Text(
                selected?.title ?: "Questman",
                Modifier.weight(1f).padding(horizontal = 10.dp),
                color = MwBone, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                fontFamily = MwDisplay
            )
            QuestmanButton("Refresh") { refreshData = true; refresh++ }
        }
        if (selected == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuestmanSection.entries.forEach { tab ->
                    QuestmanButton(
                        tab.label, Modifier.weight(1f), selected = section == tab
                    ) {
                        section = tab
                        limit = QuestmanRepository.PageSize
                    }
                }
            }
        }
        // Thin bar while a reply is on its way, so content never has to disappear to show progress.
        Box(Modifier.fillMaxWidth().heightIn(min = 2.dp)) {
            if (loading && current != null) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().heightIn(max = 2.dp),
                    color = MwBronzeLight, trackColor = MwBronzeDark
                )
            }
        }

        when {
            current == null && !timedOut -> QuestmanMessage(
                if (slowRequest) "Preparing quest history… the first open can take a moment."
                else "Loading Questman…",
                busy = true
            )
            current == null || !current.available -> {
                QuestmanMessage(
                    if (timedOut) "Questman hasn’t responded." else "Questman is unavailable."
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuestmanButton("Try again") { refreshData = true; refresh++ }
                    QuestmanButton("Open companion journal") { fallbackOpen = true }
                }
            }
            pageKind == "quests" -> {
                val visible = remember(current, showAll) {
                    current.quests
                        .filter { showAll || (!it.hidden && (!it.completed || it.pinned)) }
                        .sortedByDescending { it.pinned }
                }
                QuestmanButton(
                    if (showAll) "Showing everything — tap for active only" else "Show completed and hidden",
                    Modifier.fillMaxWidth(), selected = showAll
                ) { showAll = !showAll }
                LazyColumn(
                    Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (visible.isEmpty()) item { QuestmanMessage("No quests in this view.") }
                    items(visible, key = { it.id }) { quest ->
                        QuestmanQuestRow(
                            quest,
                            onOpen = {
                                selected = quest
                                limit = QuestmanRepository.PageSize
                            },
                            onPin = {
                                QuestmanRepository.setPinned(quest.id, !quest.pinned)
                                pinChange = quest
                                refresh++
                            }
                        )
                    }
                }
            }
            else -> {
                if (pageKind == "detail") selected?.let { QuestmanStatusRow(it) }
                LazyColumn(
                    Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (current.entries.isEmpty()) item { QuestmanMessage("No journal entries in this view.") }
                    items(current.entries) { entry -> QuestmanEntryCard(entry) }
                    if (current.more) item {
                        QuestmanButton("Show older entries", Modifier.fillMaxWidth()) {
                            limit += QuestmanRepository.PageSize
                        }
                    }
                }
            }
        }
    }
}

/** Highlights while focused, so a controller's D-pad shows where it is. */
@Composable
private fun Modifier.questmanFocusable(
    selected: Boolean = false, onClick: () -> Unit
): Modifier {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val border = when {
        focused -> BorderStroke(2.dp, MwBronzeLight)
        selected -> BorderStroke(1.dp, MwBronzeLight)
        else -> BorderStroke(1.dp, MwBronzeDark)
    }
    return this
        .clip(CardShape)
        .background(if (selected) MwSlotWorn else MwStonePanel)
        .border(border, CardShape)
        .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
}

@Composable
private fun QuestmanButton(
    label: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit
) {
    Box(
        modifier.heightIn(min = 38.dp).questmanFocusable(selected, onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) MwBronzeLight else MwBone, fontSize = 14.sp,
            fontFamily = MwDisplay, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun QuestmanQuestRow(quest: QuestmanQuest, onOpen: () -> Unit, onPin: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).questmanFocusable(quest.pinned, onOpen),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                quest.title, color = MwBone, fontSize = 15.sp, fontFamily = MwDisplay,
                fontWeight = FontWeight.Bold, maxLines = 2
            )
            val details = listOfNotNull(
                quest.giver.takeIf { it.isNotBlank() },
                "Completed".takeIf { quest.completed },
                "Hidden".takeIf { quest.hidden }
            )
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" $MIDDLE_DOT "), color = MwBoneDim, fontSize = 12.sp,
                    fontFamily = MwDisplay, maxLines = 1
                )
            }
        }
        // Own touch target so pinning never opens the quest.
        Box(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 4.dp)
                .clickable(role = Role.Button, onClickLabel = if (quest.pinned) "Unpin" else "Pin", onClick = onPin)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Star, if (quest.pinned) "Unpin quest" else "Pin quest",
                tint = if (quest.pinned) MwBronzeLight else MwBronze.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
private fun QuestmanStatusRow(quest: QuestmanQuest) {
    val chips = listOfNotNull(
        "Pinned".takeIf { quest.pinned }, "Completed".takeIf { quest.completed }, "Hidden".takeIf { quest.hidden }
    )
    val line = (listOfNotNull(quest.giver.takeIf { it.isNotBlank() }) + chips).joinToString(" $MIDDLE_DOT ")
    if (line.isNotEmpty()) Text(line, color = MwBoneDim, fontSize = 13.sp, fontFamily = MwDisplay)
}

@Composable
private fun QuestmanEntryCard(entry: QuestmanEntry) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(MwStonePanel)
            .border(1.dp, MwBronzeDark, CardShape).padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (entry.title.isNotBlank() || entry.date.isNotBlank()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.title, Modifier.weight(1f), color = MwBronzeLight, fontSize = 14.sp,
                    fontFamily = MwDisplay, fontWeight = FontWeight.Bold, maxLines = 2
                )
                if (entry.date.isNotBlank()) {
                    Text(entry.date, color = MwBoneDim, fontSize = 12.sp, fontFamily = MwDisplay)
                }
            }
        }
        Text(entry.text, color = MwBone, fontSize = 15.sp, fontFamily = MwDisplay, lineHeight = 21.sp)
    }
}

@Composable
private fun QuestmanMessage(message: String, busy: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(message, color = MwBone, fontFamily = MwDisplay)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MwBronzeLight, trackColor = MwBronzeDark)
    }
}
