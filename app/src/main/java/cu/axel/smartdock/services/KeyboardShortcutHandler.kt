package cu.axel.smartdock.services

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.view.KeyEvent
import cu.axel.smartdock.models.AppTask

class KeyboardShortcutHandler(
    private val sharedPreferences: SharedPreferences,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun lockScreen()
        fun launchPackage(packageName: String)
        fun launchIntent(intent: Intent)
        fun performGlobalAction(action: Int)
        fun togglePin()
        fun goHome()
        fun toggleSoftKeyboard()
        fun softReboot()
        fun getTopTask(): AppTask?
        fun getRunningTasks(): List<AppTask>
        fun focusTask(task: AppTask)
        fun closeTask(task: AppTask): Boolean
        fun activateDockApp(index: Int): Boolean
        fun resizeTask(mode: String, task: AppTask)
        fun launchTaskNewInstance(mode: String?, packageName: String, rememberMode: Boolean)
        fun moveTaskToDisplayIndex(packageName: String, displayIndex: Int)
        fun toggleAppMenu()
        fun dismissActiveOverlay(): Boolean
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false

        return if (event.isAltPressed) {
            handleAltShortcut(event)
        } else {
            handleDirectShortcut(event)
        }
    }

    private fun handleAltShortcut(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_L -> if (prefBool("enable_lock_desktop", true)) {
                callbacks.lockScreen()
                return true
            }

            KeyEvent.KEYCODE_P -> if (prefBool("enable_open_settings", true)) {
                callbacks.launchIntent(Intent(Settings.ACTION_SETTINGS))
                return true
            }

            KeyEvent.KEYCODE_T -> if (prefBool("enable_open_terminal", false)) {
                launchPrefPackage("app_terminal", "com.termux")
                return true
            }

            KeyEvent.KEYCODE_Q -> if (prefBool("enable_expand_notifications", true)) {
                callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
                return true
            }

            KeyEvent.KEYCODE_W -> if (prefBool("enable_toggle_pin", true)) {
                callbacks.togglePin()
                return true
            }

            KeyEvent.KEYCODE_M -> if (prefBool("enable_open_music", true)) {
                return launchPrefPackage("app_music", "")
            }

            KeyEvent.KEYCODE_B -> if (prefBool("enable_open_browser", true)) {
                return launchPrefPackage("app_browser", "")
            }

            KeyEvent.KEYCODE_A -> if (prefBool("enable_open_assist", true)) {
                return launchPrefPackage("app_assistant", "")
            }

            KeyEvent.KEYCODE_R -> if (prefBool("enable_open_rec", true)) {
                return launchPrefPackage("app_rec", "")
            }

            KeyEvent.KEYCODE_D -> {
                callbacks.goHome()
                return true
            }

            KeyEvent.KEYCODE_O -> {
                callbacks.toggleSoftKeyboard()
                return true
            }

            KeyEvent.KEYCODE_F12 -> {
                callbacks.softReboot()
                return true
            }

            KeyEvent.KEYCODE_F3 -> {
                val task = callbacks.getTopTask() ?: return false
                callbacks.resizeTask("portrait", task)
                return true
            }

            KeyEvent.KEYCODE_F4 -> if (prefBool("enable_alt_f4", true)) {
                val task = callbacks.getTopTask() ?: return false
                return callbacks.closeTask(task)
            }

            KeyEvent.KEYCODE_TAB -> if (prefBool("enable_alt_tab", true)) {
                val nextTask = pickNextTaskToFocus(callbacks.getRunningTasks(), event.isShiftPressed)
                    ?: return false
                callbacks.focusTask(nextTask)
                return true
            }

            KeyEvent.KEYCODE_1,
            KeyEvent.KEYCODE_2,
            KeyEvent.KEYCODE_3,
            KeyEvent.KEYCODE_4,
            KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_6,
            KeyEvent.KEYCODE_7,
            KeyEvent.KEYCODE_8,
            KeyEvent.KEYCODE_9 -> {
                if (event.isShiftPressed) {
                    return handleAltShiftShortcut(event.keyCode)
                }
                if (prefBool("enable_alt_numbers", true)) {
                    val index = event.keyCode - KeyEvent.KEYCODE_1
                    return callbacks.activateDockApp(index)
                }
            }

            KeyEvent.KEYCODE_DPAD_UP -> return handleWindowDirection("maximized", event.isShiftPressed)
            KeyEvent.KEYCODE_DPAD_LEFT -> return handleWindowDirection("tiled-left", event.isShiftPressed)
            KeyEvent.KEYCODE_DPAD_RIGHT -> return handleWindowDirection("tiled-right", event.isShiftPressed)
            KeyEvent.KEYCODE_DPAD_DOWN -> return handleWindowDirection("standard", event.isShiftPressed)

            else -> if (event.isShiftPressed) {
                return handleAltShiftShortcut(event.keyCode)
            }
        }
        return false
    }

    private fun handleWindowDirection(mode: String, shiftPressed: Boolean): Boolean {
        val task = callbacks.getTopTask() ?: return false
        if (shiftPressed) {
            callbacks.launchTaskNewInstance(mode, task.packageName, rememberMode = false)
        } else {
            callbacks.resizeTask(mode, task)
        }
        return true
    }

    private fun handleAltShiftShortcut(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_N && prefBool("enable_new_instance", true)) {
            val task = callbacks.getTopTask() ?: return false
            callbacks.launchTaskNewInstance(null, task.packageName, rememberMode = true)
            return true
        }
        val displayIndex = when (keyCode) {
            KeyEvent.KEYCODE_1 -> 0
            KeyEvent.KEYCODE_2 -> 1
            KeyEvent.KEYCODE_3 -> 2
            KeyEvent.KEYCODE_4 -> 3
            else -> return false
        }
        if (prefBool("enable_tiling", true)) {
            val task = callbacks.getTopTask() ?: return false
            callbacks.moveTaskToDisplayIndex(task.packageName, displayIndex)
            return true
        }
        return false
    }

    private fun handleDirectShortcut(event: KeyEvent): Boolean {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_CTRL_RIGHT -> if (prefBool("enable_ctrl_back", true)) {
                callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                true
            } else false

            KeyEvent.KEYCODE_MENU -> if (prefBool("enable_menu_recents", false)) {
                callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                true
            } else false

            KeyEvent.KEYCODE_F10 -> if (prefBool("enable_f10", true)) {
                callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
                true
            } else false

            KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_META_LEFT -> if (prefBool("enable_open_menu", true)) {
                callbacks.toggleAppMenu()
                true
            } else false

            KeyEvent.KEYCODE_ESCAPE -> callbacks.dismissActiveOverlay()

            else -> false
        }
    }

    private fun launchPrefPackage(key: String, defaultValue: String): Boolean {
        val pkg = sharedPreferences.getString(key, defaultValue).orEmpty()
        if (pkg.isEmpty()) return false
        callbacks.launchPackage(pkg)
        return true
    }

    private fun prefBool(key: String, defaultValue: Boolean): Boolean =
        sharedPreferences.getBoolean(key, defaultValue)

    companion object {
        internal fun pickNextTaskToFocus(tasks: List<AppTask>, reverse: Boolean): AppTask? {
            if (tasks.size < 2) return null
            return if (reverse) tasks.last() else tasks[1]
        }
    }
}
