package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.NytoDestination
import com.example.ui.theme.LocalNytoColors

data class NavItemSpec(
    val destination: NytoDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val primaryBottomDestinations = listOf(
    NavItemSpec(NytoDestination.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavItemSpec(NytoDestination.TODAY, "Today", Icons.Rounded.Today, Icons.Outlined.Today, "nav_today"),
    NavItemSpec(NytoDestination.NOTES, "Notes", Icons.Rounded.Description, Icons.Outlined.Description, "nav_notes"),
    NavItemSpec(NytoDestination.TODO, "To-Do", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle, "nav_todo")
)

private val secondaryDestinations = listOf(
    NavItemSpec(NytoDestination.FOLDERS, "Folders", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_folders"),
    NavItemSpec(NytoDestination.SEARCH, "Search", Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    NavItemSpec(NytoDestination.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

/**
 * Uncluttered 5-slot mobile bottom navigation bar.
 * Secondary destinations (Folders, Search, Settings) live inside the compact "More" menu.
 */
@Composable
fun NytoBottomBar(
    currentDestination: NytoDestination,
    onSelect: (NytoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var showMoreMenu by remember { mutableStateOf(false) }
    val isSecondarySelected = currentDestination in listOf(
        NytoDestination.FOLDERS,
        NytoDestination.SEARCH,
        NytoDestination.SETTINGS
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = extra.glassSurfaceStrong,
        tonalElevation = 0.dp
    ) {
        Column {
            HorizontalDivider(color = extra.cardBorder, thickness = 1.dp)
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.fillMaxWidth()
            ) {
                primaryBottomDestinations.forEach { item ->
                    val selected = currentDestination == item.destination
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelect(item.destination) },
                        modifier = Modifier.testTag(item.testTag),
                        icon = {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label
                            )
                        },
                        label = {
                            Text(
                                text = item.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }

                // Compact "More" slot housing Folders, Search, Settings
                NavigationBarItem(
                    selected = isSecondarySelected || showMoreMenu,
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.testTag("nav_more"),
                    icon = {
                        Box {
                            Icon(
                                imageVector = if (isSecondarySelected || showMoreMenu) {
                                    Icons.Rounded.GridView
                                } else {
                                    Icons.Outlined.GridView
                                },
                                contentDescription = "More destinations"
                            )
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .border(1.dp, extra.cardBorder, RoundedCornerShape(14.dp))
                            ) {
                                secondaryDestinations.forEach { item ->
                                    val active = currentDestination == item.destination
                                    DropdownMenuItem(
                                        modifier = Modifier.testTag(item.testTag),
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = null,
                                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        text = {
                                            Text(
                                                text = item.label,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            onSelect(item.destination)
                                        }
                                    )
                                }
                            }
                        }
                    },
                    label = {
                        Text(
                            text = if (isSecondarySelected) currentDestination.label else "More",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

/**
 * Adaptive navigation rail for tablets/expanded screens and future web parity.
 */
@Composable
fun NytoNavigationRail(
    currentDestination: NytoDestination,
    onSelect: (NytoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    Surface(
        modifier = modifier,
        color = extra.glassSurfaceStrong,
        tonalElevation = 0.dp
    ) {
        Row {
            NavigationRail(
                containerColor = Color.Transparent,
                header = {
                    Spacer(Modifier.height(12.dp))
                    NytoIconMark(size = 38.dp)
                    Spacer(Modifier.height(12.dp))
                }
            ) {
                (primaryBottomDestinations + secondaryDestinations).forEach { item ->
                    val selected = currentDestination == item.destination
                    NavigationRailItem(
                        selected = selected,
                        onClick = { onSelect(item.destination) },
                        modifier = Modifier.testTag("rail_${item.testTag}"),
                        icon = {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label
                            )
                        },
                        label = {
                            Text(
                                text = item.label,
                                maxLines = 1
                            )
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .background(extra.cardBorder)
            )
        }
    }
}
