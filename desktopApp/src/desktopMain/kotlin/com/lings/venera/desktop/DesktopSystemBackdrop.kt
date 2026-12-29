package com.lings.venera.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import com.lings.venera.core.AppLogger
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.jetbrains.skiko.SkiaLayer
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JComponent
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as ComposeColor

internal enum class DesktopHostPlatform {
    Windows,
    MacOS,
    Other,
    ;

    companion object {
        val current: DesktopHostPlatform by lazy {
            val osName = System.getProperty("os.name", "").lowercase(Locale.ROOT)
            when {
                osName.startsWith("windows") -> Windows
                osName.startsWith("mac") -> MacOS
                else -> Other
            }
        }
    }
}

internal fun configureMacFullSizeContent(window: ComposeWindow) {
    if (DesktopHostPlatform.current != DesktopHostPlatform.MacOS) return
    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
}

internal class DesktopSystemBackdropController(
    platform: DesktopHostPlatform,
    enabled: Boolean = true,
) {
    private val backend: NativeDesktopBackdrop? =
        if (!enabled) {
            null
        } else {
            when (platform) {
                DesktopHostPlatform.Windows -> WindowsDesktopBackdrop()
                DesktopHostPlatform.MacOS -> MacDesktopBackdrop()
                DesktopHostPlatform.Other -> null
            }
        }
    private var installedWindow: ComposeWindow? = null
    private var hierarchyListener: HierarchyListener? = null
    private var installRetryTimer: Timer? = null
    private var installScheduled = false
    private var installAttempts = 0
    private var lastInstallFailure: Throwable? = null
    private var darkAppearance: Boolean? = null
    private var tintColor: ComposeColor? = null

    var isActive by mutableStateOf(false)
        private set
    var reduceTransparency by mutableStateOf(false)
        private set

    // Re-read after returning from System Settings, without keeping a polling
    // timer or a native observer alive after the AWT window is disposed.
    fun refreshAccessibility(window: ComposeWindow) {
        if (backend !is MacDesktopBackdrop || installedWindow !== window) return
        runCatching {
            MacMainQueue.dispatch {
                val reduced = MacObjectiveC.reduceTransparency()
                EventQueue.invokeLater {
                    if (installedWindow === window) reduceTransparency = reduced
                }
            }
        }.onFailure { AppLogger.warning("Window", "Could not read macOS accessibility settings", it) }
    }

    fun install(window: ComposeWindow) {
        if (backend == null || installedWindow != null) return
        installedWindow = window
        installAttempts = 0
        lastInstallFailure = null
        val transparentLayer = runCatching { window.enableTransparentComposeLayer() }
        if (transparentLayer.getOrDefault(false).not()) {
            installedWindow = null
            AppLogger.warning(
                "Window",
                "Could not prepare the Compose rendering layer for the system backdrop",
                transparentLayer.exceptionOrNull(),
            )
            return
        }
        hierarchyListener =
            HierarchyListener { event ->
                val relevantChanges =
                    (HierarchyEvent.DISPLAYABILITY_CHANGED or HierarchyEvent.SHOWING_CHANGED).toLong()
                if (event.changeFlags and relevantChanges != 0L) scheduleInstall()
            }.also(window::addHierarchyListener)
        scheduleInstall()
    }

    fun updateAppearance(
        dark: Boolean,
        tint: ComposeColor,
    ) {
        if (darkAppearance == dark && tintColor == tint) return
        darkAppearance = dark
        tintColor = tint
        backend?.updateAppearance(dark, tint)
    }

    fun detach(window: ComposeWindow) {
        if (installedWindow !== window) return
        installRetryTimer?.stop()
        installRetryTimer = null
        hierarchyListener?.let(window::removeHierarchyListener)
        hierarchyListener = null
        installedWindow = null
        installScheduled = false
        isActive = false
        backend?.detach()
    }

    private fun scheduleInstall(delayMillis: Int = 0) {
        if (installScheduled || installedWindow == null) return
        installScheduled = true
        if (delayMillis <= 0) {
            SwingUtilities.invokeLater(::runScheduledInstall)
        } else {
            installRetryTimer =
                Timer(delayMillis) { event ->
                    (event.source as? Timer)?.stop()
                    runScheduledInstall()
                }.apply {
                    isRepeats = false
                    start()
                }
        }
    }

    private fun runScheduledInstall() {
        installRetryTimer = null
        installScheduled = false
        tryInstall()
    }

    private fun tryInstall() {
        val window = installedWindow ?: return
        val nativeHandle = runCatching { window.windowHandle }
        if (!window.isDisplayable || nativeHandle.getOrDefault(0L) == 0L) {
            retryInstall(nativeHandle.exceptionOrNull())
            return
        }
        installRetryTimer?.stop()
        installRetryTimer = null
        hierarchyListener?.let(window::removeHierarchyListener)
        hierarchyListener = null
        refreshAccessibility(window)
        runCatching {
            backend?.install(window) { success ->
                EventQueue.invokeLater {
                    if (installedWindow !== window) return@invokeLater
                    isActive = success
                    if (success) {
                        backend.updateAppearance(
                            dark = darkAppearance ?: false,
                            tint = tintColor ?: ComposeColor.White,
                        )
                    }
                }
            }
        }.onFailure { throwable ->
            AppLogger.warning("Window", "Could not install the system backdrop", throwable)
        }
    }

    private fun retryInstall(throwable: Throwable?) {
        val window = installedWindow ?: return
        if (throwable != null) lastInstallFailure = throwable
        installAttempts++
        if (installAttempts < MAX_INSTALL_ATTEMPTS) {
            scheduleInstall(RETRY_DELAY_MILLIS)
            return
        }
        hierarchyListener?.let(window::removeHierarchyListener)
        hierarchyListener = null
        AppLogger.warning(
            "Window",
            "Could not prepare the window for the system backdrop after $installAttempts attempts: " +
                "the native window handle is not ready",
            lastInstallFailure,
        )
    }

    private companion object {
        const val MAX_INSTALL_ATTEMPTS = 100
        const val RETRY_DELAY_MILLIS = 50
    }
}

private interface NativeDesktopBackdrop {
    fun install(
        window: ComposeWindow,
        onResult: (Boolean) -> Unit,
    )

    fun updateAppearance(
        dark: Boolean,
        tint: ComposeColor,
    )

    fun detach()
}

private class WindowsDesktopBackdrop : NativeDesktopBackdrop {
    private var windowHandle: WinDef.HWND? = null
    private var darkAppearance = false
    private var tintColor = ComposeColor.White
    private var continuousAcrylic = false

    override fun install(
        window: ComposeWindow,
        onResult: (Boolean) -> Unit,
    ) {
        runCatching {
            val handle = WinDef.HWND(Pointer(window.windowHandle))
            windowHandle = handle
            // Appearance attributes are optional on older Windows 10 builds.
            WindowsDwm.setWindowAttribute(
                handle = handle,
                attribute = DWMWA_USE_IMMERSIVE_DARK_MODE,
                value = if (darkAppearance) 1 else 0,
            )
            WindowsDwm.setWindowAttribute(
                handle = handle,
                attribute = DWMWA_WINDOW_CORNER_PREFERENCE,
                value = DWMWCP_ROUND,
            )
            WindowsDwm.setWindowAttribute(
                handle = handle,
                attribute = DWMWA_SYSTEMBACKDROP_TYPE,
                value = DWMSBT_NONE,
            )
            continuousAcrylic =
                WindowsComposition.setAcrylic(
                    handle = handle,
                    tint = tintColor.toWindowsAbgr(),
                )
            if (!continuousAcrylic) {
                // Only extend the DWM frame when using its system backdrop fallback.
                WindowsDwm
                    .extendFrameIntoClientArea(handle, margin = -1)
                    .requireDwmSuccess("DwmExtendFrameIntoClientArea")
                WindowsDwm
                    .setBlurBehind(handle, enabled = true)
                    .requireDwmSuccess("DwmEnableBlurBehindWindow")
                WindowsDwm
                    .setWindowAttribute(
                        handle = handle,
                        attribute = DWMWA_SYSTEMBACKDROP_TYPE,
                        value = DWMSBT_TRANSIENTWINDOW,
                    ).requireDwmSuccess("DWMWA_SYSTEMBACKDROP_TYPE")
            }
            true
        }.onFailure { throwable ->
            val handle = windowHandle
            windowHandle = null
            continuousAcrylic = false
            if (handle != null) {
                WindowsComposition.disable(handle)
                runCatching { WindowsDwm.clear(handle) }.onFailure(throwable::addSuppressed)
            }
            AppLogger.warning("Window", "Could not enable Windows Desktop Acrylic", throwable)
        }.fold(
            onSuccess = onResult,
            onFailure = { onResult(false) },
        )
    }

    override fun updateAppearance(
        dark: Boolean,
        tint: ComposeColor,
    ) {
        darkAppearance = dark
        tintColor = tint
        val handle = windowHandle ?: return
        runCatching {
            WindowsDwm.setWindowAttribute(
                handle = handle,
                attribute = DWMWA_USE_IMMERSIVE_DARK_MODE,
                value = if (dark) 1 else 0,
            )
            if (continuousAcrylic) {
                WindowsComposition.setAcrylic(
                    handle = handle,
                    tint = tint.toWindowsAbgr(),
                )
            }
        }.onFailure { throwable ->
            AppLogger.warning("Window", "Could not update the Windows backdrop appearance", throwable)
        }
    }

    override fun detach() {
        val handle = windowHandle ?: return
        windowHandle = null
        continuousAcrylic = false
        WindowsComposition.disable(handle)
        runCatching { WindowsDwm.clear(handle) }.onFailure { throwable ->
            AppLogger.warning("Window", "Could not clear the Windows system backdrop", throwable)
        }
    }

    companion object {
        const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
        const val DWMWA_SYSTEMBACKDROP_TYPE = 38
        const val DWMWCP_ROUND = 2
        const val DWMSBT_NONE = 1
        const val DWMSBT_TRANSIENTWINDOW = 3
    }
}

// Resolve the JNA proxies while the JVM creates the window. All HWND calls stay on the EDT.
internal fun prepareWindowsBackdrop() {
    thread(name = "Venera-WindowsBackdrop", isDaemon = true) {
        runCatching {
            WindowsDwm.api
            WindowsComposition.api
        }.onFailure { AppLogger.warning("Window", "Could not preload the Windows backdrop", it) }
    }
}

private object WindowsDwm {
    val api: WindowsDwmApi by lazy {
        Native.load("dwmapi", WindowsDwmApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }

    fun setWindowAttribute(
        handle: WinDef.HWND,
        attribute: Int,
        value: Int,
    ): Int {
        val data = Memory(Int.SIZE_BYTES.toLong())
        data.setInt(0L, value)
        return api.DwmSetWindowAttribute(handle, attribute, data, Int.SIZE_BYTES)
    }

    fun extendFrameIntoClientArea(
        handle: WinDef.HWND,
        margin: Int,
    ): Int = api.DwmExtendFrameIntoClientArea(handle, WindowsMargins(margin))

    fun setBlurBehind(
        handle: WinDef.HWND,
        enabled: Boolean,
    ): Int {
        val region =
            if (enabled) {
                GDI32.INSTANCE.CreateRectRgn(0, 0, -1, -1)
                    ?: error("Could not create the DWM blur region")
            } else {
                null
            }
        return try {
            api.DwmEnableBlurBehindWindow(handle, WindowsBlurBehind(enabled, region))
        } finally {
            if (region != null) GDI32.INSTANCE.DeleteObject(region)
        }
    }

    fun clear(handle: WinDef.HWND) {
        setWindowAttribute(
            handle = handle,
            attribute = WindowsDesktopBackdrop.DWMWA_SYSTEMBACKDROP_TYPE,
            value = WindowsDesktopBackdrop.DWMSBT_NONE,
        )
        setBlurBehind(handle, enabled = false)
        extendFrameIntoClientArea(handle, margin = 0)
    }
}

private object WindowsComposition {
    private const val WCA_ACCENT_POLICY = 19
    private const val ACCENT_DISABLED = 0
    private const val ACCENT_ENABLE_ACRYLICBLURBEHIND = 4
    private const val ACCENT_DRAW_ALL_BORDERS = 2

    val api: WindowsCompositionApi? by lazy {
        runCatching {
            Native.load("user32", WindowsCompositionApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()
    }

    fun setAcrylic(
        handle: WinDef.HWND,
        tint: Int,
    ): Boolean =
        setAccent(
            handle = handle,
            state = ACCENT_ENABLE_ACRYLICBLURBEHIND,
            flags = ACCENT_DRAW_ALL_BORDERS,
            tint = tint,
        )

    fun disable(handle: WinDef.HWND) {
        setAccent(
            handle = handle,
            state = ACCENT_DISABLED,
            flags = 0,
            tint = 0,
        )
    }

    private fun setAccent(
        handle: WinDef.HWND,
        state: Int,
        flags: Int,
        tint: Int,
    ): Boolean =
        runCatching {
            val accentPolicy =
                WindowsAccentPolicy(
                    state = state,
                    flags = flags,
                    gradientColor = tint,
                ).apply { write() }
            val attributeData =
                WindowsCompositionAttributeData(
                    attribute = WCA_ACCENT_POLICY,
                    data = accentPolicy.pointer,
                    dataSize = BaseTSD.SIZE_T(accentPolicy.size().toLong()),
                ).apply { write() }
            (api?.SetWindowCompositionAttribute(handle, attributeData) ?: 0) != 0
        }.getOrDefault(false)
}

internal interface WindowsDwmApi : StdCallLibrary {
    @Suppress("FunctionName")
    fun DwmSetWindowAttribute(
        handle: WinDef.HWND,
        attribute: Int,
        value: Pointer,
        valueSize: Int,
    ): Int

    @Suppress("FunctionName")
    fun DwmExtendFrameIntoClientArea(
        handle: WinDef.HWND,
        margins: WindowsMargins,
    ): Int

    @Suppress("FunctionName")
    fun DwmEnableBlurBehindWindow(
        handle: WinDef.HWND,
        blurBehind: WindowsBlurBehind,
    ): Int
}

internal interface WindowsCompositionApi : StdCallLibrary {
    @Suppress("FunctionName")
    fun SetWindowCompositionAttribute(
        handle: WinDef.HWND,
        data: WindowsCompositionAttributeData,
    ): Int
}

@Structure.FieldOrder("state", "flags", "gradientColor", "animationId")
@Suppress("unused") // JNA accesses the native structure fields reflectively.
internal class WindowsAccentPolicy(
    @JvmField
    var state: Int,
    @JvmField
    var flags: Int,
    @JvmField
    var gradientColor: Int,
) : Structure() {
    @JvmField
    var animationId: Int = 0
}

@Structure.FieldOrder("attribute", "data", "dataSize")
@Suppress("unused") // JNA accesses the native structure fields reflectively.
internal class WindowsCompositionAttributeData(
    @JvmField
    var attribute: Int,
    @JvmField
    var data: Pointer,
    @JvmField
    var dataSize: BaseTSD.SIZE_T,
) : Structure()

@Structure.FieldOrder("leftWidth", "rightWidth", "topHeight", "bottomHeight")
@Suppress("unused") // JNA accesses the native structure fields reflectively.
internal class WindowsMargins(
    margin: Int,
) : Structure() {
    @JvmField
    var leftWidth: Int = margin

    @JvmField
    var rightWidth: Int = margin

    @JvmField
    var topHeight: Int = margin

    @JvmField
    var bottomHeight: Int = margin
}

@Structure.FieldOrder("flags", "enable", "blurRegion", "transitionOnMaximized")
@Suppress("unused") // JNA accesses the native structure fields reflectively.
internal class WindowsBlurBehind(
    enabled: Boolean,
    region: WinDef.HRGN?,
) : Structure() {
    @JvmField
    var flags: Int = DWM_BB_ENABLE or if (enabled) DWM_BB_BLURREGION else 0

    @JvmField
    var enable: WinDef.BOOL = WinDef.BOOL(enabled)

    @JvmField
    var blurRegion: WinDef.HRGN? = region

    @JvmField
    var transitionOnMaximized: WinDef.BOOL = WinDef.BOOL(false)

    private companion object {
        const val DWM_BB_ENABLE = 0x1
        const val DWM_BB_BLURREGION = 0x2
    }
}

private fun Int.requireDwmSuccess(operation: String) {
    check(this == 0) {
        "$operation failed with HRESULT 0x${toUInt().toString(16).padStart(8, '0')}"
    }
}

private fun ComposeColor.toWindowsAbgr(): Int {
    val redChannel = (red * 255F).roundToInt().coerceIn(0, 255)
    val greenChannel = (green * 255F).roundToInt().coerceIn(0, 255)
    val blueChannel = (blue * 255F).roundToInt().coerceIn(0, 255)
    return (WINDOWS_ACRYLIC_TINT_ALPHA shl 24) or
        (blueChannel shl 16) or
        (greenChannel shl 8) or
        redChannel
}

private const val WINDOWS_ACRYLIC_TINT_ALPHA = 1

private class MacDesktopBackdrop : NativeDesktopBackdrop {
    @Volatile
    private var generation = 0L
    private var installed: MacBackdropWindow? = null
    private var darkAppearance: Boolean? = null

    override fun install(
        window: ComposeWindow,
        onResult: (Boolean) -> Unit,
    ) {
        val windowPointer = Pointer(window.windowHandle)
        val installGeneration = ++generation
        val initialDark = darkAppearance
        runCatching {
            MacMainQueue.dispatch {
                if (generation != installGeneration) return@dispatch
                val result = runCatching { MacObjectiveC.installVisualEffect(windowPointer, initialDark) }
                EventQueue.invokeLater {
                    if (generation != installGeneration) return@invokeLater
                    result.onSuccess { backdrop ->
                        installed = backdrop
                        AppLogger.info("Window", "macOS backdrop: ${backdrop.material}")
                        // The app's theme may have loaded while AppKit was installing the view.
                        darkAppearance?.takeIf { it != initialDark }?.let(::applyAppearance)
                    }
                    result.exceptionOrNull()?.let { throwable ->
                        AppLogger.warning("Window", "Could not enable macOS Vibrancy", throwable)
                    }
                    onResult(installed != null)
                }
            }
        }.onFailure { throwable ->
            AppLogger.warning("Window", "Could not schedule macOS Vibrancy installation", throwable)
            onResult(false)
        }
    }

    override fun updateAppearance(
        dark: Boolean,
        tint: ComposeColor,
    ) {
        if (dark == darkAppearance) return
        darkAppearance = dark
        applyAppearance(dark)
    }

    private fun applyAppearance(dark: Boolean) {
        val backdrop = installed ?: return
        val current = generation
        runCatching {
            MacMainQueue.dispatch {
                if (generation == current) MacObjectiveC.updateAppearance(backdrop, dark)
            }
        }.onFailure { AppLogger.warning("Window", "Could not schedule macOS appearance update", it) }
    }

    override fun detach() {
        // The window hierarchy owns the effect. Never queue removal using a pointer that
        // AppKit may already have released during window teardown.
        generation++
        installed = null
    }
}

private class MacBackdropWindow(
    val number: Long,
    val handle: Pointer,
    val material: String,
)

private object MacObjectiveC {
    private val library by lazy { NativeLibrary.getInstance("objc") }
    private val appKit by lazy { NativeLibrary.getInstance("AppKit") }
    private val getClassFunction: Function by lazy { library.getFunction("objc_getClass") }
    private val registerSelectorFunction: Function by lazy { library.getFunction("sel_registerName") }
    private val messageSendFunction: Function by lazy { library.getFunction("objc_msgSend") }
    private val selectors = ConcurrentHashMap<String, Pointer>()

    fun reduceTransparency(): Boolean {
        val workspace = sendPointer(objectiveCClass("NSWorkspace"), "sharedWorkspace") ?: return false
        return sendBool(workspace, "accessibilityDisplayShouldReduceTransparency")
    }

    fun installVisualEffect(
        window: Pointer,
        dark: Boolean?,
    ): MacBackdropWindow {
        val number = messageSendFunction.invokeLong(arrayOf(window, selector("windowNumber")))
        if (dark != null) setWindowAppearance(window, dark)
        val contentView = sendPointer(window, "contentView").requirePointer("NSWindow.contentView")
        // AWT's content view hosts the Metal layers. Even its lowest subview can obscure
        // those layers. Keep AWT as the window's content view and put the material behind it.
        val frameView = sendPointer(contentView, "superview").requirePointer("NSWindow.contentView.superview")
        val effectView = newView(objectiveCClass("NSVisualEffectView"))
        var addedToWindow = false
        try {
            sendVoid(effectView, "setBlendingMode:", NS_VISUAL_EFFECT_BLENDING_BEHIND_WINDOW)
            sendVoid(effectView, "setMaterial:", NS_VISUAL_EFFECT_MATERIAL_SIDEBAR)
            sendVoid(effectView, "setState:", NS_VISUAL_EFFECT_STATE_ACTIVE)
            sendVoid(effectView, "setEmphasized:", NATIVE_TRUE)
            sendVoid(effectView, "setTranslatesAutoresizingMaskIntoConstraints:", NATIVE_FALSE)

            sendVoid(
                frameView,
                "addSubview:positioned:relativeTo:",
                effectView,
                NS_WINDOW_BELOW,
                contentView,
            )
            addedToWindow = true
            pinToEdges(effectView, contentView)
            val glass = addLiquidGlassIfAvailable(effectView)
            val clearColor = sendPointer(objectiveCClass("NSColor"), "clearColor").requirePointer("NSColor.clearColor")
            sendVoid(window, "setOpaque:", NATIVE_FALSE)
            sendVoid(window, "setBackgroundColor:", clearColor)
            sendVoid(window, "setHasShadow:", NATIVE_TRUE)
            return MacBackdropWindow(number, window, if (glass) "Liquid Glass" else "Vibrancy")
        } catch (throwable: Throwable) {
            if (addedToWindow) sendVoid(effectView, "removeFromSuperview")
            throw throwable
        } finally {
            // Balance alloc/init. A successful addSubview retains the view.
            sendVoid(effectView, "release")
        }
    }

    fun updateAppearance(
        backdrop: MacBackdropWindow,
        dark: Boolean,
    ) {
        // Look up the live window on AppKit's queue rather than messaging a pointer
        // retained by the AWT side after a close or a window-number change.
        val app = sendPointer(objectiveCClass("NSApplication"), "sharedApplication") ?: return
        val window = sendPointer(app, "windowWithWindowNumber:", backdrop.number) ?: return
        if (window == backdrop.handle) setWindowAppearance(window, dark)
    }

    private fun setWindowAppearance(
        window: Pointer,
        dark: Boolean,
    ) {
        // Set the window, so both Vibrancy and Liquid Glass inherit the correct
        // material even when the reader theme differs from the system appearance.
        val symbol = if (dark) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua"
        val name = appKit.getGlobalVariableAddress(symbol).getPointer(0).requirePointer(symbol)
        val appearance = sendPointer(objectiveCClass("NSAppearance"), "appearanceNamed:", name).requirePointer(symbol)
        sendVoid(window, "setAppearance:", appearance)
    }

    private fun sendBool(
        receiver: Pointer,
        selectorName: String,
    ): Boolean = messageSendFunction.invokeInt(arrayOf(receiver, selector(selectorName))) and 0xff != 0

    private fun newView(type: Pointer): Pointer {
        val allocated = sendPointer(type, "alloc").requirePointer("NSView.alloc")
        return sendPointer(allocated, "init").requirePointer("NSView.init")
    }

    // The visual effect samples the desktop. On macOS 26+ a single glass surface over it
    // spans the title bar and sidebar. Both views stay below the AWT content.
    private fun addLiquidGlassIfAvailable(backdrop: Pointer): Boolean {
        val glassClass = getClassFunction.invokePointer(arrayOf("NSGlassEffectView")) ?: return false
        return runCatching {
            val glass = newView(glassClass)
            try {
                sendVoid(glass, "setTranslatesAutoresizingMaskIntoConstraints:", NATIVE_FALSE)
                sendVoid(backdrop, "addSubview:", glass)
                pinToEdges(glass, backdrop)
            } catch (failure: Throwable) {
                sendVoid(glass, "removeFromSuperview")
                throw failure
            } finally {
                sendVoid(glass, "release")
            }
        }.onFailure { AppLogger.warning("Window", "Falling back to macOS Vibrancy", it) }.isSuccess
    }

    private fun pinToEdges(
        effectView: Pointer,
        contentView: Pointer,
    ) {
        listOf("leadingAnchor", "trailingAnchor", "topAnchor", "bottomAnchor").forEach { anchorName ->
            val effectAnchor = sendPointer(effectView, anchorName).requirePointer("effectView.$anchorName")
            val contentAnchor = sendPointer(contentView, anchorName).requirePointer("contentView.$anchorName")
            val constraint =
                sendPointer(effectAnchor, "constraintEqualToAnchor:", contentAnchor)
                    .requirePointer("$anchorName constraint")
            sendVoid(constraint, "setActive:", NATIVE_TRUE)
        }
    }

    private fun objectiveCClass(name: String): Pointer =
        getClassFunction.invokePointer(arrayOf(name)).requirePointer("Objective-C class $name")

    private fun selector(name: String): Pointer =
        selectors.getOrPut(name) {
            registerSelectorFunction.invokePointer(arrayOf(name)).requirePointer("Objective-C selector $name")
        }

    private fun sendPointer(
        receiver: Pointer,
        selectorName: String,
        vararg arguments: Any?,
    ): Pointer? = messageSendFunction.invokePointer(callArguments(receiver, selectorName, arguments))

    private fun sendVoid(
        receiver: Pointer,
        selectorName: String,
        vararg arguments: Any?,
    ) {
        messageSendFunction.invokeVoid(callArguments(receiver, selectorName, arguments))
    }

    private fun callArguments(
        receiver: Pointer,
        selectorName: String,
        arguments: Array<out Any?>,
    ): Array<Any?> =
        arrayOfNulls<Any?>(arguments.size + 2).also { values ->
            values[0] = receiver
            values[1] = selector(selectorName)
            arguments.forEachIndexed { index, argument -> values[index + 2] = argument }
        }

    private fun Pointer?.requirePointer(name: String): Pointer {
        if (this == null || Pointer.nativeValue(this) == 0L) error("$name is unavailable")
        return this
    }

    private const val NS_VISUAL_EFFECT_BLENDING_BEHIND_WINDOW = 0L
    private const val NS_VISUAL_EFFECT_STATE_ACTIVE = 1L
    private const val NS_VISUAL_EFFECT_MATERIAL_SIDEBAR = 7L
    private const val NS_WINDOW_BELOW = -1L
    private const val NATIVE_FALSE: Byte = 0
    private const val NATIVE_TRUE: Byte = 1
}

private object MacMainQueue {
    private val library by lazy { NativeLibrary.getInstance("System") }
    private val mainQueue by lazy {
        library.getGlobalVariableAddress("_dispatch_main_q")
            ?: error("The macOS main dispatch queue is unavailable")
    }
    private val dispatchAsyncFunction: Function by lazy { library.getFunction("dispatch_async_f") }
    private val nextJobId = AtomicLong(1L)
    private val jobs = ConcurrentHashMap<Long, () -> Unit>()
    private val callback =
        object : MacDispatchCallback {
            override fun invoke(context: Pointer?) {
                val jobId = context?.let(Pointer::nativeValue) ?: return
                runCatching { jobs.remove(jobId)?.invoke() }
                    .onFailure { throwable ->
                        AppLogger.warning("Window", "A macOS window operation failed", throwable)
                    }
            }
        }

    fun dispatch(job: () -> Unit) {
        val jobId = nextJobId.getAndIncrement()
        jobs[jobId] = job
        runCatching {
            dispatchAsyncFunction.invokeVoid(
                arrayOf(
                    mainQueue,
                    Pointer.createConstant(jobId),
                    callback,
                ),
            )
        }.onFailure {
            jobs.remove(jobId)
            throw it
        }
    }
}

internal interface MacDispatchCallback : Callback {
    fun invoke(context: Pointer?)
}

private fun ComposeWindow.enableTransparentComposeLayer(): Boolean {
    val skiaLayer = findSkiaLayer() ?: return false
    skiaLayer.background = TransparentAwtColor
    skiaLayer.transparency = true
    var component: Component? = skiaLayer
    while (component != null && component !== this) {
        component.background = TransparentAwtColor
        if (component is JComponent) {
            component.isOpaque = false
        }
        component = component.parent
    }
    rootPane.isOpaque = false
    rootPane.background = TransparentAwtColor
    layeredPane.isOpaque = false
    layeredPane.background = TransparentAwtColor
    contentPane.background = TransparentAwtColor
    validate()
    repaint()
    return true
}

internal fun Container.findSkiaLayer(): SkiaLayer? {
    components.forEach { component ->
        if (component is SkiaLayer) return component
        if (component is Container) component.findSkiaLayer()?.let { return it }
    }
    return null
}

private val TransparentAwtColor = Color(0, 0, 0, 0)
