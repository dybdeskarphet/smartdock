package cu.axel.smartdock.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class IconPackPreferenceTest {

    @Test
    fun buildIconPackEntries_deduplicatesPackagesWhileKeepingIndicesAligned() {
        val entries = IconPackPreference.buildIconPackEntries(
            defaultPackage = "cu.axel.smartdock",
            defaultLabel = "System",
            discoveredPackages = listOf(
                "com.pack.alpha",
                "com.pack.alpha",
                "com.pack.beta",
                "com.pack.alpha",
                "com.pack.gamma"
            ),
            labelProvider = { pkg ->
                when (pkg) {
                    "com.pack.alpha" -> "Alpha Icons"
                    "com.pack.beta" -> "Beta Icons"
                    "com.pack.gamma" -> "Gamma Icons"
                    else -> ""
                }
            }
        )

        assertEquals(
            listOf(
                "cu.axel.smartdock" to "System",
                "com.pack.alpha" to "Alpha Icons",
                "com.pack.beta" to "Beta Icons",
                "com.pack.gamma" to "Gamma Icons"
            ),
            entries
        )
    }
}
