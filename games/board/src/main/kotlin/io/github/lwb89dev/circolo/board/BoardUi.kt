package io.github.lwb89dev.circolo.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.table.SpeedToggleButton
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.table.R as TableR

/**
 * Interactive visual picker for all 7 realistic board styles, showing a live crop of each
 * procedurally rendered material texture.
 */
@Composable
fun BoardStylePicker(
    selected: BoardStyle,
    backgammon: Boolean = false,
    onSelect: (BoardStyle) -> Unit,
) {
    SectionTitle(stringResource(R.string.board_choose_style))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        items(BoardStyle.entries) { style ->
            val isSelected = style == selected
            val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(if (isSelected) 2.5.dp else 1.dp, borderColor),
                tonalElevation = if (isSelected) 4.dp else 1.dp,
                modifier = Modifier
                    .width(134.dp)
                    .clickable { onSelect(style) }
                    .testTag("board-style-${style.name.lowercase()}"),
            ) {
                Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Image(
                        painter = painterResource(if (backgammon) style.backgammonDrawable else style.squareDrawable),
                        contentDescription = stringResource(style.titleRes),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (backgammon) 1.35f else 1f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    Text(
                        text = stringResource(style.titleRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(style.subtitleRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Modal dialog to switch between all 7 board styles live while seated at the table. */
@Composable
fun BoardStyleDialog(
    selected: BoardStyle,
    backgammon: Boolean = false,
    onSelect: (BoardStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.board_choose_style)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardStyle.entries.forEach { style ->
                    val isSelected = style == selected
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth().clickable {
                            onSelect(style)
                            onDismiss()
                        },
                    ) {
                        Row(
                            Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                painter = painterResource(if (backgammon) style.backgammonDrawable else style.squareDrawable),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(6.dp)),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(style.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                                Text(
                                    stringResource(style.subtitleRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onDismiss) { Text(stringResource(R.string.board_close)) }
        },
    )
}

/** 7-level difficulty picker shared by Dama, Scacchi, and Backgammon (1..7, up to Extreme). */
@Composable
fun BoardDifficultyPicker(
    selected: Int,
    details: List<String>,
    onSelect: (Int) -> Unit,
) {
    SectionTitle(stringResource(TableR.string.table_setup_difficulty))
    ChoiceGroup(
        options = (1..7).toList(),
        selected = selected.coerceIn(1, 7),
        label = { difficultyName(it) },
        onSelect = onSelect,
        detail = { details[it - 1] },
    )
}

/** Side choice (White or Black) for 2-player board games. */
@Composable
fun BoardSidePicker(
    humanWhite: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    SectionTitle(stringResource(R.string.board_choose_side))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = humanWhite,
            onClick = { onSelect(true) },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFFF3E7CE)).border(1.dp, Color(0xFF8C7A5B), CircleShape))
                    Text(stringResource(R.string.board_side_white))
                }
            },
        )
        FilterChip(
            selected = !humanWhite,
            onClick = { onSelect(false) },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF231F1E)).border(1.dp, Color(0xFF7B7066), CircleShape))
                    Text(stringResource(R.string.board_side_black))
                }
            },
        )
    }
}

/** Shared top header bar for board games with menu, title/subtitle, style switcher, and 2x speed. */
@Composable
fun BoardTopBar(
    title: String,
    subtitle: String,
    theme: TableTheme,
    onMenu: () -> Unit,
    onSwitchStyle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onMenu) {
            Icon(CircoloIcons.Menu, stringResource(TableR.string.table_button_menu))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = theme.onTable.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = onSwitchStyle,
            modifier = Modifier.testTag("board-switch-style"),
        ) {
            Text(
                stringResource(R.string.board_style_button),
                color = theme.accent,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        SpeedToggleButton(theme)
    }
}

/** Clean end-of-match banner rendered over the table footer. */
@Composable
fun BoardFinishCard(
    headline: String,
    detail: String,
    theme: TableTheme,
    onRematch: () -> Unit,
    onExit: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEE1D1916),
        border = BorderStroke(1.5.dp, theme.accent),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(headline, style = MaterialTheme.typography.titleLarge, color = Color(0xFFFAF3E3), fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD8CEBC))
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TableButton(stringResource(TableR.string.table_match_rematch), theme, onRematch)
                TableOutlinedButton(stringResource(TableR.string.table_match_leave), theme, onExit)
            }
        }
    }
}
