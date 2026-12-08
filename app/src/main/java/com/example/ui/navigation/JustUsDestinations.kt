package com.example.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

const val ROUTE_HOME = "home"
const val ROUTE_REMINDERS = "reminders"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_REQUESTS = "requests"
const val ROUTE_IMPORT = "import_list"
const val ARG_LIST_ID = "listId"
const val ARG_ITEM_ID = "itemId"
const val ROUTE_LIST_DETAIL = "list_detail/{$ARG_LIST_ID}?$ARG_ITEM_ID={$ARG_ITEM_ID}"

fun listDetailRoute(listId: String, itemId: String? = null): String {
    val encodedListId = Uri.encode(listId)
    return if (itemId.isNullOrBlank()) {
        "list_detail/$encodedListId"
    } else {
        "list_detail/$encodedListId?$ARG_ITEM_ID=${Uri.encode(itemId)}"
    }
}

/**
 * Top-level destinations in the Just Us navigation shell.
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(
        route = ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home",
    ),
    REMINDERS(
        route = ROUTE_REMINDERS,
        labelRes = R.string.nav_reminders,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_tab_reminders",
    ),
    SETTINGS(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
    ;

    companion object {
        fun indexOfRoute(route: String?): Int {
            return entries.indexOfFirst { it.route == route }.coerceAtLeast(0)
        }
    }
}
