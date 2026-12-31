package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlignHorizontalLeft
import androidx.compose.material.icons.filled.AlignHorizontalRight
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.local.MenuDockPosition
import com.example.data.local.UserMenuLayoutPreferences
import kotlinx.coroutines.delay
import kotlin.math.abs

data class SubmenuNavItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String = "",
    val badgeCount: Int = 0
)

data class MenuDragBannerState(
    val barLabel: String,
    val itemLabel: String,
    val pendingDockTarget: MenuDockPosition?,
    val allowDockRelocation: Boolean
)

data class MenuLayoutController(
    val layout: UserMenuLayoutPreferences = UserMenuLayoutPreferences(),
    val resolvedMainMenuDock: MenuDockPosition = MenuDockPosition.BOTTOM,
    val showMainMenuPositionOption: Boolean = true,
    val onSetMainMenuDock: (MenuDockPosition?) -> Unit = {},
    val onSetSubmenuDock: (MenuDockPosition) -> Unit = {},
    val onReorderMainMenu: (List<String>) -> Unit = {},
    val onReorderSubmenu: (screenKey: String, newOrder: List<String>) -> Unit = { _, _ -> },
    val onResetLayout: () -> Unit = {},
    val onActiveDragBannerChanged: (MenuDragBannerState?) -> Unit = {},
    val onActivePrimaryScreenChanged: (title: String?, icon: ImageVector?) -> Unit = { _, _ -> }
)

val LocalMenuLayoutController = compositionLocalOf { MenuLayoutController() }

fun <T> applyCustomOrder(
    items: List<T>,
    savedOrder: List<String>,
    keyOf: (T) -> String
): List<T> {
    if (savedOrder.isEmpty() || items.size <= 1) return items
    val indexByKey = savedOrder.withIndex().associate { (idx, key) -> key to idx }
    return items.sortedWith(
        compareBy<T> { indexByKey[keyOf(it)] ?: Int.MAX_VALUE }
    )
}

fun MenuDockPosition.iconVector(): ImageVector = when (this) {
    MenuDockPosition.TOP -> Icons.Default.VerticalAlignTop
    MenuDockPosition.BOTTOM -> Icons.Default.VerticalAlignBottom
    MenuDockPosition.LEFT -> Icons.Default.AlignHorizontalLeft
    MenuDockPosition.RIGHT -> Icons.Default.AlignHorizontalRight
}

/**
 * State holder for long-press drag-to-reorder and drag-to-relocate on any menu or submenu bar.
 * Users simply press and hold any button, slide along the bar to reorder its position,
 * or pull away from the bar toward any screen edge (Top/Bottom/Left/Right) to relocate the bar.
 */
class MenuBarDragState(
    private val relocateThresholdPx: Float
) {
    var draggingKey by mutableStateOf<String?>(null)
        private set
    var workingKeys by mutableStateOf<List<String>>(emptyList())
        private set
    var fingerRootPos by mutableStateOf(Offset.Zero)
        private set
    var pendingDockTarget by mutableStateOf<MenuDockPosition?>(null)
        private set
    var viewportBoundsInRoot by mutableStateOf<Rect?>(null)
        private set

    val isDragging: Boolean
        get() = draggingKey != null

    private var initialKeys: List<String> = emptyList()
    private var currentKeysSnapshot: List<String> = emptyList()
    private var labelByKey: Map<String, String> = emptyMap()
    private var isHorizontal: Boolean = true
    private var currentDock: MenuDockPosition = MenuDockPosition.TOP
    private var allowDockRelocation: Boolean = true
    private var barLabel: String = "Menú"
    private var onReorderCallback: (List<String>) -> Unit = {}
    private var onRelocateDockCallback: (MenuDockPosition) -> Unit = {}
    private var onBannerChangedCallback: (MenuDragBannerState?) -> Unit = {}

    private var containerRootPos: Offset = Offset.Zero
    private var rootSize: IntSize = IntSize.Zero
    private var dragStartRootPos: Offset = Offset.Zero
    private var grabOffsetFromCenter: Offset = Offset.Zero
    private var lastSwapTimestampMs: Long = 0L
    private var lastDragEndedMs: Long = 0L

    private val itemBoundsInRoot = mutableStateMapOf<String, Rect>()

    fun syncConfig(
        keys: List<String>,
        labels: Map<String, String>,
        horizontal: Boolean,
        dock: MenuDockPosition,
        allowRelocation: Boolean,
        barTitle: String,
        onReorder: (List<String>) -> Unit,
        onRelocateDock: (MenuDockPosition) -> Unit,
        onBannerChanged: (MenuDragBannerState?) -> Unit
    ) {
        currentKeysSnapshot = keys
        labelByKey = labels
        isHorizontal = horizontal
        currentDock = dock
        allowDockRelocation = allowRelocation
        barLabel = barTitle
        onReorderCallback = onReorder
        onRelocateDockCallback = onRelocateDock
        onBannerChangedCallback = onBannerChanged
        // Drop stale bounds for removed keys
        val keySet = keys.toSet()
        itemBoundsInRoot.keys.toList().forEach { existing ->
            if (existing !in keySet) itemBoundsInRoot.remove(existing)
        }
    }

    fun updateViewportBounds(coords: LayoutCoordinates) {
        viewportBoundsInRoot = coords.boundsInRoot()
    }

    fun updateContentContainerCoords(coords: LayoutCoordinates) {
        containerRootPos = coords.positionInRoot()
        rootSize = coords.findRootCoordinates().size
    }

    fun updateItemSlotBounds(key: String, coords: LayoutCoordinates) {
        itemBoundsInRoot[key] = coords.boundsInRoot()
    }

    fun shouldIgnoreClick(): Boolean {
        if (draggingKey != null) return true
        return (System.currentTimeMillis() - lastDragEndedMs) < 260L
    }

    fun visualTranslationFor(key: String): Offset {
        if (draggingKey != key) return Offset.Zero
        val currentSlot = itemBoundsInRoot[key]
        val desiredCenter = fingerRootPos - grabOffsetFromCenter
        return if (currentSlot != null) {
            desiredCenter - currentSlot.center
        } else {
            fingerRootPos - dragStartRootPos
        }
    }

    fun onDragStart(localOffset: Offset, haptic: HapticFeedback) {
        val touchRoot = containerRootPos + localOffset
        val hitEntry = itemBoundsInRoot.entries.firstOrNull { (_, rect) ->
            rect.contains(touchRoot)
        } ?: itemBoundsInRoot.entries.minByOrNull { (_, rect) ->
            val dx = touchRoot.x - rect.center.x
            val dy = touchRoot.y - rect.center.y
            dx * dx + dy * dy
        }?.takeIf { (_, rect) ->
            val dx = touchRoot.x - rect.center.x
            val dy = touchRoot.y - rect.center.y
            (dx * dx + dy * dy) <= (rect.maxDimension * rect.maxDimension)
        }

        val hitKey = hitEntry?.key ?: return
        val hitRect = hitEntry.value

        initialKeys = currentKeysSnapshot
        workingKeys = currentKeysSnapshot
        draggingKey = hitKey
        dragStartRootPos = touchRoot
        fingerRootPos = touchRoot
        grabOffsetFromCenter = touchRoot - hitRect.center
        pendingDockTarget = null
        lastSwapTimestampMs = 0L

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        publishBanner()
    }

    fun onDrag(dragAmount: Offset, haptic: HapticFeedback) {
        val activeKey = draggingKey ?: return
        fingerRootPos += dragAmount

        val totalDelta = fingerRootPos - dragStartRootPos
        val perpDistance = if (isHorizontal) abs(totalDelta.y) else abs(totalDelta.x)

        if (allowDockRelocation && perpDistance >= relocateThresholdPx) {
            val targetDock = computeTargetDock(totalDelta)
            if (targetDock != pendingDockTarget) {
                pendingDockTarget = targetDock
                if (targetDock != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                publishBanner()
            }
            return
        } else if (pendingDockTarget != null) {
            pendingDockTarget = null
            publishBanner()
        }

        // Live reordering along the bar axis
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastSwapTimestampMs < 95L) return

        val keys = workingKeys
        val currentIdx = keys.indexOf(activeKey)
        if (currentIdx < 0) return

        val draggedCenter = fingerRootPos - grabOffsetFromCenter
        val draggedAxis = if (isHorizontal) draggedCenter.x else draggedCenter.y
        val moveAxis = if (isHorizontal) dragAmount.x else dragAmount.y

        if (moveAxis >= 0f && currentIdx < keys.lastIndex) {
            val nextKey = keys[currentIdx + 1]
            val nextRect = itemBoundsInRoot[nextKey]
            if (nextRect != null) {
                val nextCenterAxis = if (isHorizontal) nextRect.center.x else nextRect.center.y
                if (draggedAxis > nextCenterAxis) {
                    val mutable = keys.toMutableList()
                    mutable[currentIdx] = nextKey
                    mutable[currentIdx + 1] = activeKey
                    workingKeys = mutable
                    lastSwapTimestampMs = nowMs
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    return
                }
            }
        }

        if (moveAxis <= 0f && currentIdx > 0) {
            val prevKey = keys[currentIdx - 1]
            val prevRect = itemBoundsInRoot[prevKey]
            if (prevRect != null) {
                val prevCenterAxis = if (isHorizontal) prevRect.center.x else prevRect.center.y
                if (draggedAxis < prevCenterAxis) {
                    val mutable = keys.toMutableList()
                    mutable[currentIdx] = prevKey
                    mutable[currentIdx - 1] = activeKey
                    workingKeys = mutable
                    lastSwapTimestampMs = nowMs
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }

    fun onDragEnd() {
        val activeKey = draggingKey
        val finalDock = pendingDockTarget
        val finalOrder = workingKeys
        val startOrder = initialKeys

        draggingKey = null
        pendingDockTarget = null
        workingKeys = emptyList()
        lastDragEndedMs = System.currentTimeMillis()
        onBannerChangedCallback(null)

        if (activeKey == null) return

        if (allowDockRelocation && finalDock != null && finalDock != currentDock) {
            onRelocateDockCallback(finalDock)
        } else if (finalOrder.isNotEmpty() && finalOrder != startOrder) {
            onReorderCallback(finalOrder)
        }
    }

    fun onDragCancel() {
        draggingKey = null
        pendingDockTarget = null
        workingKeys = emptyList()
        lastDragEndedMs = System.currentTimeMillis()
        onBannerChangedCallback(null)
    }

    private fun computeTargetDock(totalDelta: Offset): MenuDockPosition? {
        val w = rootSize.width.toFloat().coerceAtLeast(1f)
        val h = rootSize.height.toFloat().coerceAtLeast(1f)
        val nx = (fingerRootPos.x / w).coerceIn(0f, 1f)
        val ny = (fingerRootPos.y / h).coerceIn(0f, 1f)

        val candidate = when (currentDock) {
            MenuDockPosition.BOTTOM -> {
                if (totalDelta.y < -relocateThresholdPx) {
                    when {
                        nx < 0.28f -> MenuDockPosition.LEFT
                        nx > 0.72f -> MenuDockPosition.RIGHT
                        else -> MenuDockPosition.TOP
                    }
                } else null
            }
            MenuDockPosition.TOP -> {
                if (totalDelta.y > relocateThresholdPx) {
                    when {
                        nx < 0.28f -> MenuDockPosition.LEFT
                        nx > 0.72f -> MenuDockPosition.RIGHT
                        else -> MenuDockPosition.BOTTOM
                    }
                } else null
            }
            MenuDockPosition.LEFT -> {
                if (totalDelta.x > relocateThresholdPx) {
                    when {
                        ny < 0.28f -> MenuDockPosition.TOP
                        ny > 0.72f -> MenuDockPosition.BOTTOM
                        else -> MenuDockPosition.RIGHT
                    }
                } else null
            }
            MenuDockPosition.RIGHT -> {
                if (totalDelta.x < -relocateThresholdPx) {
                    when {
                        ny < 0.28f -> MenuDockPosition.TOP
                        ny > 0.72f -> MenuDockPosition.BOTTOM
                        else -> MenuDockPosition.LEFT
                    }
                } else null
            }
        }
        return candidate?.takeIf { it != currentDock }
    }

    private fun publishBanner() {
        val activeKey = draggingKey
        if (activeKey == null) {
            onBannerChangedCallback(null)
        } else {
            onBannerChangedCallback(
                MenuDragBannerState(
                    barLabel = barLabel,
                    itemLabel = labelByKey[activeKey].orEmpty(),
                    pendingDockTarget = pendingDockTarget,
                    allowDockRelocation = allowDockRelocation
                )
            )
        }
    }
}

@Composable
fun rememberMenuBarDragState(
    keys: List<String>,
    labels: Map<String, String>,
    isHorizontal: Boolean,
    currentDock: MenuDockPosition,
    allowDockRelocation: Boolean,
    barTitle: String,
    onReorder: (List<String>) -> Unit,
    onRelocateDock: (MenuDockPosition) -> Unit,
    onBannerChanged: (MenuDragBannerState?) -> Unit
): MenuBarDragState {
    val density = LocalDensity.current
    val relocateThresholdPx = remember(density) { with(density) { 92.dp.toPx() } }
    val state = remember(relocateThresholdPx) { MenuBarDragState(relocateThresholdPx) }
    SideEffect {
        state.syncConfig(
            keys = keys,
            labels = labels,
            horizontal = isHorizontal,
            dock = currentDock,
            allowRelocation = allowDockRelocation,
            barTitle = barTitle,
            onReorder = onReorder,
            onRelocateDock = onRelocateDock,
            onBannerChanged = onBannerChanged
        )
    }
    return state
}

@Composable
fun MenuDragAutoScrollEffect(
    dragState: MenuBarDragState,
    scrollState: ScrollState,
    isHorizontal: Boolean
) {
    val density = LocalDensity.current
    val edgeZonePx = remember(density) { with(density) { 42.dp.toPx() } }
    val stepPx = remember(density) { with(density) { 8.dp.toPx() } }

    LaunchedEffect(dragState.isDragging, isHorizontal) {
        while (dragState.isDragging) {
            val bounds = dragState.viewportBoundsInRoot
            if (bounds != null && dragState.pendingDockTarget == null) {
                val pos = dragState.fingerRootPos
                val delta = if (isHorizontal) {
                    when {
                        pos.x > bounds.right - edgeZonePx -> stepPx
                        pos.x < bounds.left + edgeZonePx -> -stepPx
                        else -> 0f
                    }
                } else {
                    when {
                        pos.y > bounds.bottom - edgeZonePx -> stepPx
                        pos.y < bounds.top + edgeZonePx -> -stepPx
                        else -> 0f
                    }
                }
                if (delta != 0f) {
                    scrollState.scrollBy(delta)
                }
            }
            delay(16L)
        }
    }
}

/**
 * Floating feedback pill displayed cleanly while the user holds and drags a menu/submenu button.
 */
@Composable
fun MenuDragFloatingFeedbackBanner(
    banner: MenuDragBannerState?,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (banner != null) {
            val targetDock = banner.pendingDockTarget
            val isRelocating = targetDock != null
            val containerColor = if (isRelocating) scheme.primary else scheme.inverseSurface
            val contentColor = if (isRelocating) scheme.onPrimary else scheme.inverseOnSurface
            val icon = targetDock?.iconVector() ?: Icons.Default.OpenWith
            val primaryText = if (isRelocating) {
                "Soltar para reubicar ${banner.barLabel}: ${targetDock!!.labelEs}"
            } else {
                "Moviendo «${banner.itemLabel}»"
            }
            val helperText = if (isRelocating) {
                "Borde seleccionado • Suelte el botón para aplicar"
            } else if (banner.allowDockRelocation) {
                "Deslice para reordenar • Aleje del borde para mover la barra"
            } else {
                "Deslice arriba o abajo para cambiar el orden"
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = containerColor,
                contentColor = contentColor,
                shadowElevation = 8.dp,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (isRelocating) scheme.secondary else scheme.primary.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("menu_drag_feedback_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = primaryText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = helperText,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Universal relocatable & reorderable submenu container.
 * No extra move icons: users press and hold any submenu button to reorder its position
 * or pull it away from the bar to relocate the submenu strip to Top, Bottom, Left, or Right.
 */
@Composable
fun DockableSubmenuLayout(
    screenKey: String,
    screenTitle: String,
    items: List<SubmenuNavItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    asPrimaryMainMenu: Boolean = false,
    pinnedHeaderUnderTopSubmenu: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val controller = LocalMenuLayoutController.current
    val haptic = LocalHapticFeedback.current
    val dock = if (asPrimaryMainMenu) {
        controller.layout.mainMenuDock ?: MenuDockPosition.BOTTOM
    } else {
        controller.layout.submenuDock
    }
    val isHorizontal = dock == MenuDockPosition.TOP || dock == MenuDockPosition.BOTTOM
    val savedOrder = controller.layout.submenuOrders[screenKey].orEmpty()
    val orderedItems = remember(items, savedOrder) {
        applyCustomOrder(items, savedOrder) { it.key }
    }
    val itemsByKey = remember(orderedItems) { orderedItems.associateBy { it.key } }
    val baseKeys = remember(orderedItems) { orderedItems.map { it.key } }
    val labelsByKey = remember(orderedItems) { orderedItems.associate { it.key to it.label } }

    val dragState = rememberMenuBarDragState(
        keys = baseKeys,
        labels = labelsByKey,
        isHorizontal = isHorizontal,
        currentDock = dock,
        allowDockRelocation = true,
        barTitle = if (asPrimaryMainMenu) "Menú Principal" else "Submenú",
        onReorder = { newOrder -> controller.onReorderSubmenu(screenKey, newOrder) },
        onRelocateDock = { newDock ->
            if (asPrimaryMainMenu) {
                controller.onSetMainMenuDock(newDock)
            } else {
                controller.onSetSubmenuDock(newDock)
            }
        },
        onBannerChanged = { banner -> controller.onActiveDragBannerChanged(banner) }
    )

    val activePrimaryItem = remember(asPrimaryMainMenu, selectedKey, itemsByKey) {
        if (asPrimaryMainMenu) itemsByKey[selectedKey] else null
    }
    LaunchedEffect(asPrimaryMainMenu, activePrimaryItem?.label, activePrimaryItem?.icon) {
        if (asPrimaryMainMenu) {
            controller.onActivePrimaryScreenChanged(activePrimaryItem?.label, activePrimaryItem?.icon)
        }
    }

    DisposableEffect(screenKey, asPrimaryMainMenu) {
        onDispose {
            if (dragState.isDragging) {
                dragState.onDragCancel()
            }
            controller.onActiveDragBannerChanged(null)
            if (asPrimaryMainMenu) {
                controller.onActivePrimaryScreenChanged(null, null)
            }
        }
    }

    val displayedItems = remember(dragState.draggingKey, dragState.workingKeys, itemsByKey, orderedItems) {
        if (dragState.isDragging && dragState.workingKeys.isNotEmpty()) {
            dragState.workingKeys.mapNotNull { itemsByKey[it] }
        } else {
            orderedItems
        }
    }

    val horizontalBar: @Composable () -> Unit = {
        val scheme = MaterialTheme.colorScheme
        val scrollState = rememberScrollState()
        MenuDragAutoScrollEffect(
            dragState = dragState,
            scrollState = scrollState,
            isHorizontal = true
        )
        Surface(
            color = if (asPrimaryMainMenu) scheme.surfaceContainer else scheme.surfaceContainerLow,
            tonalElevation = if (asPrimaryMainMenu) 3.dp else 2.dp,
            shadowElevation = if (asPrimaryMainMenu && dock == MenuDockPosition.BOTTOM) 6.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (asPrimaryMainMenu) "primary_submenu_dock_bar_$screenKey" else "submenu_dock_bar_$screenKey")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (dock == MenuDockPosition.BOTTOM) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (asPrimaryMainMenu && dock == MenuDockPosition.BOTTOM) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            } else Modifier
                        )
                        .onGloballyPositioned { coords -> dragState.updateViewportBounds(coords) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState, enabled = !dragState.isDragging)
                            .onGloballyPositioned { coords -> dragState.updateContentContainerCoords(coords) }
                            .pointerInput(dragState) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { localOffset -> dragState.onDragStart(localOffset, haptic) },
                                    onDragEnd = { dragState.onDragEnd() },
                                    onDragCancel = { dragState.onDragCancel() },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragState.onDrag(dragAmount, haptic)
                                    }
                                )
                            }
                            .padding(horizontal = if (asPrimaryMainMenu) 8.dp else 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (asPrimaryMainMenu) 5.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        displayedItems.forEach { item ->
                            key(item.key) {
                                val isBeingDragged = dragState.draggingKey == item.key
                                val scale by animateFloatAsState(
                                    targetValue = if (isBeingDragged) 1.07f else 1f,
                                    animationSpec = spring(stiffness = 500f),
                                    label = "submenu_chip_drag_scale"
                                )
                                val translation = dragState.visualTranslationFor(item.key)
                                val chipLabel = if (item.badgeCount > 0 && !item.label.contains("(")) {
                                    "${item.label} (${item.badgeCount})"
                                } else item.label

                                Box(
                                    modifier = Modifier
                                        .zIndex(if (isBeingDragged) 20f else 0f)
                                        .onGloballyPositioned { coords ->
                                            dragState.updateItemSlotBounds(item.key, coords)
                                        }
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            translationX = translation.x
                                            translationY = if (isBeingDragged) translation.y.coerceIn(-48f, 48f) else 0f
                                            shadowElevation = if (isBeingDragged) 12.dp.toPx() else 0f
                                            alpha = if (dragState.isDragging && !isBeingDragged) 0.78f else 1f
                                        }
                                ) {
                                    if (asPrimaryMainMenu) {
                                        val isSelected = selectedKey == item.key
                                        val itemBg = when {
                                            isSelected -> scheme.primary
                                            isBeingDragged -> scheme.secondaryContainer
                                            else -> Color.Transparent
                                        }
                                        val itemFg = when {
                                            isSelected -> scheme.onPrimary
                                            isBeingDragged -> scheme.onSecondaryContainer
                                            else -> scheme.onSurfaceVariant
                                        }
                                        Surface(
                                            selected = isSelected,
                                            onClick = {
                                                if (!dragState.shouldIgnoreClick()) {
                                                    onSelect(item.key)
                                                }
                                            },
                                            color = itemBg,
                                            contentColor = itemFg,
                                            shape = RoundedCornerShape(14.dp),
                                            shadowElevation = if (isSelected || isBeingDragged) 4.dp else 0.dp,
                                            border = when {
                                                isBeingDragged -> BorderStroke(2.dp, scheme.primary)
                                                isSelected -> BorderStroke(1.5.dp, scheme.secondary)
                                                else -> null
                                            },
                                            modifier = Modifier
                                                .widthIn(min = 74.dp)
                                                .heightIn(min = 54.dp)
                                                .then(if (item.testTag.isNotBlank()) Modifier.testTag(item.testTag) else Modifier)
                                        ) {
                                            Box(modifier = Modifier.widthIn(min = 74.dp)) {
                                                if (isSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopCenter)
                                                            .fillMaxWidth()
                                                            .height(3.dp)
                                                            .background(scheme.secondary)
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    BadgedBox(
                                                        badge = {
                                                            if (item.badgeCount > 0) {
                                                                Badge { Text(item.badgeCount.toString()) }
                                                            }
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = item.icon,
                                                            contentDescription = item.label,
                                                            tint = itemFg,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = item.label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            lineHeight = 12.sp
                                                        ),
                                                        color = itemFg,
                                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        ColoredSubmenuChip(
                                            selected = selectedKey == item.key,
                                            onClick = {
                                                if (!dragState.shouldIgnoreClick()) {
                                                    onSelect(item.key)
                                                }
                                            },
                                            label = chipLabel,
                                            icon = item.icon,
                                            modifier = if (item.testTag.isNotBlank()) Modifier.testTag(item.testTag) else Modifier
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (dock == MenuDockPosition.TOP) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
                }
            }
        }
    }

    val verticalRail: @Composable () -> Unit = {
        val scheme = MaterialTheme.colorScheme
        val scrollState = rememberScrollState()
        MenuDragAutoScrollEffect(
            dragState = dragState,
            scrollState = scrollState,
            isHorizontal = false
        )
        Surface(
            color = scheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier
                .width(86.dp)
                .fillMaxHeight()
                .testTag("submenu_dock_rail_$screenKey")
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                if (dock == MenuDockPosition.RIGHT) {
                    VerticalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords -> dragState.updateViewportBounds(coords) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, enabled = !dragState.isDragging)
                            .onGloballyPositioned { coords -> dragState.updateContentContainerCoords(coords) }
                            .pointerInput(dragState) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { localOffset -> dragState.onDragStart(localOffset, haptic) },
                                    onDragEnd = { dragState.onDragEnd() },
                                    onDragCancel = { dragState.onDragCancel() },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragState.onDrag(dragAmount, haptic)
                                    }
                                )
                            }
                            .padding(horizontal = 5.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        displayedItems.forEach { item ->
                            key(item.key) {
                                val isBeingDragged = dragState.draggingKey == item.key
                                val scale by animateFloatAsState(
                                    targetValue = if (isBeingDragged) 1.07f else 1f,
                                    animationSpec = spring(stiffness = 500f),
                                    label = "submenu_rail_drag_scale"
                                )
                                val translation = dragState.visualTranslationFor(item.key)
                                val isSelected = selectedKey == item.key
                                val containerColor = if (isSelected) scheme.primary else scheme.secondaryContainer
                                val contentColor = if (isSelected) scheme.onPrimary else scheme.onSecondaryContainer
                                val borderColor = when {
                                    isBeingDragged -> scheme.primary
                                    isSelected -> scheme.secondary
                                    else -> scheme.outlineVariant
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isBeingDragged) 20f else 0f)
                                        .onGloballyPositioned { coords ->
                                            dragState.updateItemSlotBounds(item.key, coords)
                                        }
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            translationX = if (isBeingDragged) translation.x.coerceIn(-48f, 48f) else 0f
                                            translationY = translation.y
                                            shadowElevation = if (isBeingDragged) 12.dp.toPx() else 0f
                                            alpha = if (dragState.isDragging && !isBeingDragged) 0.78f else 1f
                                        }
                                ) {
                                    Surface(
                                        selected = isSelected,
                                        onClick = {
                                            if (!dragState.shouldIgnoreClick()) {
                                                onSelect(item.key)
                                            }
                                        },
                                        color = containerColor,
                                        contentColor = contentColor,
                                        shape = RoundedCornerShape(11.dp),
                                        shadowElevation = if (isSelected || isBeingDragged) 4.dp else 0.dp,
                                        border = BorderStroke(if (isSelected || isBeingDragged) 2.dp else 1.dp, borderColor),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .then(if (item.testTag.isNotBlank()) Modifier.testTag(item.testTag) else Modifier)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.label,
                                                tint = contentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = item.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                                                color = contentColor,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (dock == MenuDockPosition.LEFT) {
                    VerticalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
                }
            }
        }
    }

    val bottomSafeContentMod = if (asPrimaryMainMenu && dock != MenuDockPosition.BOTTOM) {
        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    } else Modifier

    when (dock) {
        MenuDockPosition.TOP -> {
            Column(modifier = modifier.fillMaxSize()) {
                if (displayedItems.isNotEmpty()) {
                    horizontalBar()
                }
                pinnedHeaderUnderTopSubmenu?.invoke()
                Box(modifier = Modifier.weight(1f).fillMaxWidth().then(bottomSafeContentMod), content = content)
            }
        }
        MenuDockPosition.BOTTOM -> {
            Column(modifier = modifier.fillMaxSize()) {
                pinnedHeaderUnderTopSubmenu?.invoke()
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
                if (displayedItems.isNotEmpty()) {
                    horizontalBar()
                }
            }
        }
        MenuDockPosition.LEFT -> {
            Row(modifier = modifier.fillMaxSize().then(bottomSafeContentMod)) {
                if (displayedItems.isNotEmpty()) {
                    verticalRail()
                }
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    pinnedHeaderUnderTopSubmenu?.invoke()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
                }
            }
        }
        MenuDockPosition.RIGHT -> {
            Row(modifier = modifier.fillMaxSize().then(bottomSafeContentMod)) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    pinnedHeaderUnderTopSubmenu?.invoke()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
                }
                if (displayedItems.isNotEmpty()) {
                    verticalRail()
                }
            }
        }
    }
}
