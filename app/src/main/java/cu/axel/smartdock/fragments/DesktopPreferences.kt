package cu.axel.smartdock.fragments

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import cu.axel.smartdock.R

class DesktopPreferences : PreferenceFragmentCompat() {
    private var defaultHomePref: Preference? = null

    override fun onCreatePreferences(arg0: Bundle?, arg1: String?) {
        setPreferencesFromResource(R.xml.preferences_desktop, arg1)
        defaultHomePref = findPreference("set_default_home")
        defaultHomePref?.setOnPreferenceClickListener {
            openDefaultHomeChooser(requireContext())
            true
        }
        updateDefaultHomeSummary()
    }

    override fun onResume() {
        super.onResume()
        updateDefaultHomeSummary()
    }

    private fun updateDefaultHomeSummary() {
        val ctx = context ?: return
        val isDefault = isDefaultHomeApp(ctx)
        defaultHomePref?.setSummary(
            if (isDefault) R.string.set_default_home_active else R.string.set_default_home_summary
        )
    }

    private fun openDefaultHomeChooser(context: Context) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null &&
            roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        ) {
            try {
                startActivityForResult(
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME),
                    REQUEST_HOME_ROLE
                )
                return
            } catch (_: Exception) {
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    companion object {
        private const val REQUEST_HOME_ROLE = 710

        internal fun isDefaultHomeApp(context: Context): Boolean {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            }
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = context.packageManager.resolveActivity(homeIntent, 0)
            return resolved?.activityInfo?.packageName == context.packageName
        }
    }
}
