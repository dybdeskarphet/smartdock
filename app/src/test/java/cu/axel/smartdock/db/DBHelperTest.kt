package cu.axel.smartdock.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DBHelperTest {

    private lateinit var db: DBHelper

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = DBHelper(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun getLaunchMode_returnsNullWhenUnset() {
        assertNull(db.getLaunchMode("com.example.missing"))
    }

    @Test
    fun saveLaunchMode_insertsAndUpdatesPerPackage() {
        db.saveLaunchMode("com.example.app", "standard")
        assertEquals("standard", db.getLaunchMode("com.example.app"))

        db.saveLaunchMode("com.example.app", "maximized")
        assertEquals("maximized", db.getLaunchMode("com.example.app"))
    }
}
