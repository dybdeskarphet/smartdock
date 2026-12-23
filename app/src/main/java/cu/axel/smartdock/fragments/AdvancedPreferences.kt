package cu.axel.smartdock.fragments

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.core.content.edit
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import cu.axel.smartdock.R
import cu.axel.smartdock.activities.LAUNCHER_ACTION
import cu.axel.smartdock.preferences.SliderPreference
import cu.axel.smartdock.services.ACTION_RESTART_UI
import cu.axel.smartdock.utils.BackupManager
import cu.axel.smartdock.utils.DeviceUtils
import cu.axel.smartdock.utils.Utils

private const val SAVE_REQUEST_CODE = 236
private const val OPEN_REQUEST_CODE = 632

class AdvancedPreferences : PreferenceFragmentCompat() {
    private var rootAvailable = false
    private var backupSyncSwitch: SwitchPreferenceCompat? = null
    override fun onCreatePreferences(arg0: Bundle?, arg1: String?) {
        setPreferencesFromResource(R.xml.preferences_advanced, arg1)
        var hasWriteSettingsPermission = DeviceUtils.hasWriteSettingsPermission(requireContext())

        findPreference<Preference>("restart_ui")?.setOnPreferenceClickListener {
            val ctx = requireContext()
            ctx.sendBroadcast(
                Intent(LAUNCHER_ACTION)
                    .setPackage(ctx.packageName)
                    .putExtra("action", ACTION_RESTART_UI)
            )
            Toast.makeText(ctx, R.string.restarting_dock, Toast.LENGTH_SHORT).show()
            true
        }

        findPreference<Preference>("soft_reboot")!!.setOnPreferenceClickListener {
            DeviceUtils.softReboot()
            false
        }

        findPreference<Preference>("share_display_info")!!.setOnPreferenceClickListener {
            val displayInfo = StringBuilder()
            DeviceUtils.getDisplays(requireContext()).forEach { displayInfo.appendLine(it) }
            startActivity(
                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, displayInfo.toString())
                    .setType("text/plain")
            )
            false
        }

        val result = DeviceUtils.runAsRoot("cat /system/build.prop")
        rootAvailable = result != "error"

        findPreference<Preference>("root_category")!!.isEnabled = rootAvailable
        if (rootAvailable && !hasWriteSettingsPermission) {
            DeviceUtils.grantPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
            hasWriteSettingsPermission = DeviceUtils.hasWriteSettingsPermission(requireContext())
        }

        if (hasWriteSettingsPermission) {
            findPreference<Preference>("secure_category")!!.isEnabled = true
            findPreference<Preference>("custom_display_size")!!.setOnPreferenceClickListener {
                showDisplaySizeDialog(requireContext())
                true
            }
            findPreference<Preference>("status_icon_blacklist")!!.setOnPreferenceClickListener {
                showIBDialog(requireContext())
                false
            }
            val disableHeadsUp = findPreference<SwitchPreferenceCompat>("disable_heads_up")!!
            disableHeadsUp.isChecked = DeviceUtils.getGlobalSetting(
                requireContext(),
                DeviceUtils.HEADS_UP_ENABLED,
                1
            ) == 0
            disableHeadsUp.setOnPreferenceChangeListener { _, isChecked ->
                DeviceUtils.putGlobalSetting(
                    requireContext(),
                    DeviceUtils.HEADS_UP_ENABLED,
                    if (isChecked as Boolean) 0 else 1
                )
            }
        }

        findPreference<Preference>("backup_preferences")!!.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                launchCreateBackupDocument()
                false
            }
        findPreference<Preference>("restore_preferences")!!.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                    .addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    )
                startActivityForResult(intent, OPEN_REQUEST_CODE)
                false
            }
        backupSyncSwitch = findPreference(BackupManager.PREF_SYNC_ENABLED)
        updateBackupSyncSummary()
        backupSyncSwitch?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            val ctx = requireContext()
            if (enabled && BackupManager.getSyncUri(ctx) == null) {
                launchCreateBackupDocument()
                false
            } else {
                if (enabled) {
                    BackupManager.scheduleAutoSync(ctx)
                }
                updateBackupSyncSummary(enabledOverride = enabled)
                true
            }
        }
        val dockHeight = findPreference<SliderPreference>("dock_height")!!
        dockHeight.setOnDialogShownListener(object : SliderPreference.OnDialogShownListener {
            override fun onDialogShown() {
                val slider = dockHeight.slider
                slider.isTickVisible = false
                slider.labelBehavior = LabelFormatter.LABEL_GONE
                slider.stepSize = 1f
                slider.valueFrom = 36f
                slider.valueTo = 70f
                slider.value =
                    (dockHeight.sharedPreferences!!.getString(dockHeight.key, "56")!!
                        .toFloatOrNull() ?: 56f).coerceIn(36f, 70f)
                slider.clearOnChangeListeners()
                slider.clearOnSliderTouchListeners()
                slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                    override fun onStartTrackingTouch(slider: Slider) {}
                    override fun onStopTrackingTouch(slider: Slider) {
                        dockHeight.sharedPreferences!!.edit {
                            putString(dockHeight.key, slider.value.toInt().toString())
                        }
                    }
                })
                slider.addOnChangeListener { _, value, fromUser ->
                    if (!fromUser) {
                        dockHeight.sharedPreferences!!.edit {
                            putString(dockHeight.key, value.toInt().toString())
                        }
                    }
                }
            }
        })

        val windowScale: EditTextPreference = findPreference("scale_factor")!!
        windowScale.setOnBindEditTextListener { editText ->
            editText.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            editText.imeOptions = EditorInfo.IME_ACTION_GO
        }

        windowScale.setOnPreferenceChangeListener { _, newValue ->
            val value = newValue as String
            value.isNotEmpty() && value.toFloat() > 0
        }

        val iconPadding: EditTextPreference = findPreference("icon_padding")!!
        iconPadding.setOnBindEditTextListener { editText ->
            editText.inputType = InputType.TYPE_CLASS_NUMBER
            editText.imeOptions = EditorInfo.IME_ACTION_GO
        }
        iconPadding.setOnPreferenceChangeListener { _, newValue ->
            (newValue as String).isNotEmpty()
        }
    }

    private fun showDisplaySizeDialog(context: Context) {
        val dialog = MaterialAlertDialogBuilder(context)
        dialog.setTitle(R.string.custom_display_size_title)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_display_size, null)
        val contentEt = view.findViewById<EditText>(R.id.display_size_et)
        contentEt.setText(DeviceUtils.getSecureSetting(context, DeviceUtils.DISPLAY_SIZE, "") + "")
        dialog.setPositiveButton(R.string.ok) { _, _ ->
            val value = contentEt.text.toString()
            val size = if (value == "0") "" else value
            if (DeviceUtils.putSecureSetting(
                    context,
                    DeviceUtils.DISPLAY_SIZE,
                    size
                ) && rootAvailable
            ) showRebootDialog(requireContext(), true)
        }
        dialog.setNegativeButton(getString(R.string.cancel), null)
        dialog.setView(view)
        dialog.show()
    }

    private fun showIBDialog(context: Context) {
        val dialog = MaterialAlertDialogBuilder(context)
        dialog.setTitle(R.string.icon_blacklist)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_icon_blacklist, null)
        val contentEt = view.findViewById<EditText>(R.id.icon_blacklist_et)
        contentEt.setText(DeviceUtils.getSecureSetting(context, DeviceUtils.ICON_BLACKLIST, ""))
        dialog.setPositiveButton(R.string.ok) { _, _ ->
            DeviceUtils.putSecureSetting(
                context,
                DeviceUtils.ICON_BLACKLIST, contentEt.text.toString()
            )
        }
        dialog.setNegativeButton(getString(R.string.cancel), null)
        dialog.setView(view)
        dialog.show()
    }

    private fun showRebootDialog(context: Context, softReboot: Boolean) {
        val dialog = MaterialAlertDialogBuilder(context)
        dialog.setTitle(getString(R.string.reboot_required_title))
        dialog.setMessage(getString(R.string.reboot_required_text))
        dialog.setPositiveButton(getString(R.string.ok)) { _, _ ->
            if (softReboot) DeviceUtils.softReboot() else DeviceUtils.reboot()
        }
        dialog.setNegativeButton(getString(R.string.cancel), null)
        dialog.show()
    }

    private fun launchCreateBackupDocument() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(
                Intent.EXTRA_TITLE,
                requireContext().packageName + "_backup_" + Utils.currentDateString + ".sdp"
            )
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        startActivityForResult(intent, SAVE_REQUEST_CODE)
    }

    private fun updateBackupSyncSummary(enabledOverride: Boolean? = null) {
        val ctx = context ?: return
        val enabled = enabledOverride ?: BackupManager.isAutoSyncActive(ctx)
        val fileName = BackupManager.getSyncDisplayName(ctx)
        backupSyncSwitch?.summary = when {
            enabled && !fileName.isNullOrBlank() -> getString(R.string.backup_sync_summary_active, fileName)
            !fileName.isNullOrBlank() -> getString(R.string.backup_sync_summary_paused, fileName)
            else -> getString(R.string.backup_sync_summary_unlinked)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, intent: Intent?) {
        if (resultCode == Activity.RESULT_OK) {
            val data = intent?.data ?: return
            val ctx = context ?: return
            if (requestCode == SAVE_REQUEST_CODE) {
                if (BackupManager.writeBackupToUri(ctx, data)) {
                    BackupManager.linkSyncFile(ctx, data, enableAutoSync = true)
                    backupSyncSwitch?.isChecked = true
                    updateBackupSyncSummary(enabledOverride = true)
                    Toast.makeText(ctx, R.string.preferences_saved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, R.string.backup_failed, Toast.LENGTH_SHORT).show()
                }
            } else if (requestCode == OPEN_REQUEST_CODE) {
                if (BackupManager.readAndRestoreFromUri(ctx, data)) {
                    BackupManager.linkSyncFile(ctx, data, enableAutoSync = true)
                    backupSyncSwitch?.isChecked = true
                    updateBackupSyncSummary(enabledOverride = true)
                    Toast.makeText(ctx, R.string.preferences_restored, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, R.string.restore_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
