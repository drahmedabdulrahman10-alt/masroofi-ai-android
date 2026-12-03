package com.example

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.DefaultCategories
import com.example.data.local.MasroofiDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device instrumented smoke test verifying Masroofi AI package identity and Room v3 schema.
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun verifyPackageAndRoomSchemaOnDevice() = runBlocking {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)

        val db = Room.inMemoryDatabaseBuilder(appContext, MasroofiDatabase::class.java).build()
        try {
            db.dao().insertCategoriesIgnore(DefaultCategories.all())
            val seeded = db.dao().getAllCategories()
            assertTrue(seeded.size >= 15)
        } finally {
            db.close()
        }
    }
}
