package cu.axel.smartdock.utils

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.util.LruCache

object AppMetadataCache {
    private val labelCache = LruCache<String, String>(128)
    private val iconCache = LruCache<String, Drawable>(128)

    @Synchronized
    fun getActivityLabel(pm: PackageManager, component: ComponentName): String {
        val key = "act:${component.packageName}/${component.className}"
        labelCache.get(key)?.let { return it }
        val label = pm.getActivityInfo(component, 0).loadLabel(pm).toString()
        labelCache.put(key, label)
        return label
    }

    private fun isolateDrawable(source: Drawable): Drawable =
        source.constantState?.newDrawable()?.mutate() ?: source.mutate()

    @Synchronized
    fun getActivityIcon(pm: PackageManager, component: ComponentName): Drawable {
        val key = "act:${component.packageName}/${component.className}"
        iconCache.get(key)?.let { return isolateDrawable(it) }
        val icon = pm.getActivityIcon(component)
        iconCache.put(key, icon)
        return isolateDrawable(icon)
    }

    @Synchronized
    fun getApplicationLabel(pm: PackageManager, packageName: String): String {
        val key = "pkg:$packageName"
        labelCache.get(key)?.let { return it }
        val appInfo = pm.getApplicationInfo(packageName, 0)
        val label = pm.getApplicationLabel(appInfo).toString()
        labelCache.put(key, label)
        return label
    }

    @Synchronized
    fun getApplicationIcon(pm: PackageManager, packageName: String): Drawable {
        val key = "pkg:$packageName"
        iconCache.get(key)?.let { return isolateDrawable(it) }
        val icon = pm.getApplicationIcon(packageName)
        iconCache.put(key, icon)
        return isolateDrawable(icon)
    }

    @Synchronized
    fun invalidatePackage(packageName: String) {
        val pkgKey = "pkg:$packageName"
        val actPrefix = "act:$packageName/"
        labelCache.remove(pkgKey)
        iconCache.remove(pkgKey)
        for (key in labelCache.snapshot().keys) {
            if (key.startsWith(actPrefix)) labelCache.remove(key)
        }
        for (key in iconCache.snapshot().keys) {
            if (key.startsWith(actPrefix)) iconCache.remove(key)
        }
    }

    @Synchronized
    fun invalidateAll() {
        labelCache.evictAll()
        iconCache.evictAll()
    }
}
