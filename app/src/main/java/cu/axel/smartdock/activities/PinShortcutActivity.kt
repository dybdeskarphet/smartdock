package cu.axel.smartdock.activities

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import cu.axel.smartdock.R
import cu.axel.smartdock.services.ACTION_SHORTCUTS_UPDATED
import cu.axel.smartdock.services.DESKTOP_APP_PINNED
import cu.axel.smartdock.services.DOCK_SERVICE_ACTION
import cu.axel.smartdock.utils.DeepShortcutManager
import cu.axel.smartdock.utils.PinnedShortcutsRepository

class PinShortcutActivity : AppCompatActivity() {
    private var activeDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handlePinIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePinIntent(intent)
    }

    override fun onDestroy() {
        dismissActiveDialog()
        super.onDestroy()
    }

    private fun dismissActiveDialog() {
        activeDialog?.setOnCancelListener(null)
        activeDialog?.dismiss()
        activeDialog = null
    }

    private fun handlePinIntent(pinIntent: Intent?) {
        dismissActiveDialog()
        val launcherApps = getSystemService(LAUNCHER_APPS_SERVICE) as LauncherApps
        val request = runCatching {
            pinIntent?.let { launcherApps.getPinItemRequest(it) }
        }.getOrNull()
        if (request == null ||
            !request.isValid ||
            request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT
        ) {
            finish()
            return
        }
        val shortcutInfo = request.shortcutInfo
        if (shortcutInfo == null) {
            finish()
            return
        }

        val label = shortcutInfo.shortLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.longLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.id
        val icon = DeepShortcutManager.getShortcutIcon(shortcutInfo, this)

        if (isFinishing || isDestroyed) return

        val dialogBuilder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add_shortcut_to_desktop_title)
            .setMessage(getString(R.string.add_shortcut_to_desktop_message, label))
            .setPositiveButton(R.string.add) { _, _ ->
                if (acceptPinRequest(request)) {
                    PinnedShortcutsRepository.addShortcut(this, shortcutInfo, icon)
                    sendBroadcast(
                        Intent(DOCK_SERVICE_ACTION)
                            .setPackage(packageName)
                            .putExtra("action", DESKTOP_APP_PINNED)
                    )
                    sendBroadcast(
                        Intent(LAUNCHER_ACTION)
                            .setPackage(packageName)
                            .putExtra("action", ACTION_SHORTCUTS_UPDATED)
                    )
                    Toast.makeText(
                        this,
                        getString(R.string.shortcut_added_to_desktop, label),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                finish()
            }
            .setNegativeButton(R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }

        if (icon != null) {
            dialogBuilder.setIcon(icon)
        }
        activeDialog = dialogBuilder.show()
    }

    companion object {
        internal fun safeAcceptPin(isValid: () -> Boolean, accept: () -> Boolean): Boolean =
            runCatching { isValid() && accept() }.getOrDefault(false)

        internal fun acceptPinRequest(request: LauncherApps.PinItemRequest): Boolean =
            safeAcceptPin(isValid = { request.isValid }, accept = { request.accept() })
    }
}
