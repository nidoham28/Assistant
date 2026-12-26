package io.naira.assistant.features.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun NairaNavRail(
    currentRoute: String?,
    onTabSelected: (MainTab) -> Unit,
    onMicClick: () -> Unit,
    selectedTab: String? = currentRoute,
    micSelected: Boolean = currentRoute == MainTab.Chat.route,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier
                    .width(84.dp)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Top),
            ) {
                MainTab.entries.forEach { tab ->
                    NavRailItem(
                        tab = tab,
                        selected = selectedTab == tab.route,
                        onClick = { onTabSelected(tab) },
                    )
                }
                MicRailItem(
                    selected = micSelected,
                    onClick = onMicClick,
                )
            }
        }
    }
}

@Composable
private fun NavRailItem(
    tab: MainTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .width(68.dp)
            .height(60.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = if (selected) activeColor else inactiveColor,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = tab.label,
            color = if (selected) activeColor else inactiveColor,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun MicRailItem(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .width(68.dp)
            .height(60.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Mic,
            contentDescription = "Mic",
            tint = if (selected) activeColor else inactiveColor,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = "Mic",
            color = if (selected) activeColor else inactiveColor,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
