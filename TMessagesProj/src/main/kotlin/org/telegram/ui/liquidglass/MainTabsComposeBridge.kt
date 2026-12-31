package org.telegram.ui.liquidglass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.telegram.messenger.FileLoader
import org.telegram.messenger.UserConfig
import java.io.File

/**
 * Bridge hosting the Jetpack Compose 5-layer Liquid Glass FloatingBottomNavBar inside
 * Telegram's View-based MainTabsActivity.
 */
class MainTabsComposeBridge(
    private val onTabSelectedListener: TabActionListener,
    private val backdropProvider: BackdropProvider
) {

    interface TabActionListener {
        fun onTabSelected(index: Int, tabId: Int)
        fun onTabLongPressed(index: Int, tabId: Int)
    }

    interface BackdropProvider {
        fun drawBackdrop(canvas: Canvas, width: Int, height: Int, originX: Float, dockTopPx: Float)
    }

    companion object {
        const val TAB_ID_CHATS = 0
        const val TAB_ID_NEWS = 1
        const val TAB_ID_CONTACTS = 2
        const val TAB_ID_SETTINGS = 3
        const val TAB_ID_CALLS = 4
        const val TAB_ID_PROFILE = 5

        @JvmStatic
        fun applyProgressiveBlur(view: View, isBottomEdge: Boolean, maxSigma: Float) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) return
            runCatching {
                val effect = LiquidGlassShaders.createProgressiveBlurEffect(
                    widthPx = w.toFloat(),
                    heightPx = h.toFloat(),
                    maxSigma = maxSigma,
                    falloff = 1.6f,
                    isBottomEdge = isBottomEdge
                )
                view.setRenderEffect(effect)
            }
        }

        @JvmStatic
        fun loadUserAvatarBitmap(account: Int): Bitmap? {
            return runCatching {
                val user = UserConfig.getInstance(account).currentUser ?: return null
                val photo = user.photo?.photo_small ?: return null
                val file: File = FileLoader.getInstance(account).getPathToAttach(photo, true)
                if (file.exists() && file.length() > 0L) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    null
                }
            }.getOrNull()
        }

        private fun unselectedIconFor(tabId: Int): ImageVector = when (tabId) {
            TAB_ID_CHATS -> Icons.Outlined.ChatBubbleOutline
            TAB_ID_NEWS -> Icons.Outlined.DynamicFeed
            TAB_ID_CONTACTS -> Icons.Outlined.Contacts
            TAB_ID_SETTINGS -> Icons.Outlined.Settings
            TAB_ID_CALLS -> Icons.Outlined.Call
            TAB_ID_PROFILE -> Icons.Outlined.PersonOutline
            else -> Icons.Outlined.ChatBubbleOutline
        }

        private fun selectedIconFor(tabId: Int): ImageVector = when (tabId) {
            TAB_ID_CHATS -> Icons.Rounded.ChatBubble
            TAB_ID_NEWS -> Icons.Rounded.DynamicFeed
            TAB_ID_CONTACTS -> Icons.Rounded.Contacts
            TAB_ID_SETTINGS -> Icons.Rounded.Settings
            TAB_ID_CALLS -> Icons.Rounded.Call
            TAB_ID_PROFILE -> Icons.Rounded.Person
            else -> Icons.Rounded.ChatBubble
        }
    }

    private var tabsState by mutableStateOf<List<DockTabItem>>(emptyList())
    private var selectedIndexState by mutableIntStateOf(0)
    private var pagerScrollState by mutableStateOf<Float?>(null)
    private var isDarkState by mutableStateOf(true)
    private var accentColorState by mutableStateOf(Color(0xFF4BA2F5))
    private var backdropRevisionState by mutableIntStateOf(0)
    private var composeViewRef: ComposeView? = null

    fun createComposeView(context: Context): ComposeView {
        val view = ComposeView(context).apply {
            clipChildren = false
            clipToPadding = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val tabs = tabsState
                if (tabs.isNotEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        FloatingBottomNavBar(
                            tabs = tabs,
                            selectedIndex = selectedIndexState,
                            isDark = isDarkState,
                            accentColor = accentColorState,
                            backdropDrawCallback = { canvas, width, height, originX, dockTopPx ->
                                backdropProvider.drawBackdrop(canvas, width, height, originX, dockTopPx)
                            },
                            backdropRevision = backdropRevisionState,
                            pagerScrollPosition = pagerScrollState,
                            onTabSelected = { index ->
                                val item = tabs.getOrNull(index) ?: return@FloatingBottomNavBar
                                onTabSelectedListener.onTabSelected(index, item.id)
                            },
                            onTabLongPressed = { index ->
                                val item = tabs.getOrNull(index) ?: return@FloatingBottomNavBar
                                onTabSelectedListener.onTabLongPressed(index, item.id)
                            }
                        )
                    }
                }
            }
        }
        composeViewRef = view
        return view
    }

    fun updateTabs(
        ids: IntArray,
        labels: Array<String>,
        badges: Array<String?>,
        badgeAlerts: BooleanArray,
        profileAvatar: Bitmap?,
        selectedIndex: Int
    ) {
        val items = ArrayList<DockTabItem>(ids.size)
        for (i in ids.indices) {
            val id = ids[i]
            items.add(
                DockTabItem(
                    id = id,
                    label = labels.getOrElse(i) { "" },
                    unselectedIcon = unselectedIconFor(id),
                    selectedIcon = selectedIconFor(id),
                    badgeText = badges.getOrNull(i),
                    isBadgeAlert = badgeAlerts.getOrElse(i) { false },
                    avatarBitmap = if (id == TAB_ID_PROFILE) profileAvatar else null
                )
            )
        }
        tabsState = items
        selectedIndexState = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    }

    fun updateSelection(selectedIndex: Int) {
        selectedIndexState = selectedIndex.coerceIn(0, (tabsState.size - 1).coerceAtLeast(0))
    }

    fun updatePagerScroll(position: Float?) {
        pagerScrollState = position
    }

    fun updateTheme(isDark: Boolean, accentColorArgb: Int) {
        isDarkState = isDark
        accentColorState = Color(accentColorArgb)
    }

    fun invalidateBackdrop() {
        backdropRevisionState++
    }

    fun dispose() {
        composeViewRef?.disposeComposition()
        composeViewRef = null
    }
}
