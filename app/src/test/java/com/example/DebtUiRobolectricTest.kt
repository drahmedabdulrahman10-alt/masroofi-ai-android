package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MasroofiDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.SecureKeyStorage
import com.example.data.repository.FinanceRepository
import com.example.ui.MasroofiApp
import com.example.ui.viewmodel.MasroofiViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class DebtUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MasroofiDatabase
    private lateinit var prefsRepository: AppPreferencesRepository
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MasroofiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val testDataStore = object : DataStore<Preferences> {
            private val mutex = Mutex()
            private val state = MutableStateFlow(emptyPreferences())
            override val data: Flow<Preferences> = state
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                mutex.withLock {
                    val updated = transform(state.value)
                    state.value = updated
                    updated
                }
        }
        prefsRepository = AppPreferencesRepository(context, SecureKeyStorage(context), testDataStore)
        repository = FinanceRepository(database.dao(), prefsRepository)
        runBlocking {
            repository.ensureDefaultCategoriesSeeded()
            prefsRepository.setOpeningBalance(100_000L) // 1,000 EGP
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `home debts card opens debts screen, adds person and debt entry, updates home balance, and settles`() {
        val viewModel = MasroofiViewModel(repository)
        composeTestRule.setContent {
            MasroofiApp(viewModel = viewModel)
        }
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.uiState.value.isLoaded
        }
        composeTestRule.waitForIdle()

        // Home debts card shows empty state button "أضف أول شخص"
        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("home_debts_card"))
        composeTestRule.onNodeWithTag("home_debts_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_debts_card").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debts_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debts_add_person_fab").performClick()
        composeTestRule.waitForIdle()

        // Add person dialog opened directly -> add "كريم"
        composeTestRule.onNodeWithTag("person_name_input").performTextInput("كريم")
        composeTestRule.onNodeWithTag("person_phone_input").performTextInput("01012345678")
        composeTestRule.onNodeWithTag("person_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { database.dao().getAllPeople().size == 1 }
        }
        composeTestRule.waitForIdle()

        // Person detail screen should be open for "كريم"
        composeTestRule.onNodeWithText("كريم").assertIsDisplayed()
        composeTestRule.onNodeWithTag("person_action_LENT").performClick()
        composeTestRule.waitForIdle()

        // Record lending 250 EGP (affectsBalance defaults ON)
        composeTestRule.onNodeWithTag("debt_entry_amount_input").performTextInput("250")
        composeTestRule.onNodeWithTag("debt_entry_note_input").performTextInput("سلفة مواصلات")
        composeTestRule.onNodeWithTag("debt_entry_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { database.dao().getAllDebtEntries().size == 1 }
        }
        composeTestRule.waitForIdle()

        // Settle person -> confirm settle dialog
        composeTestRule.onNodeWithTag("person_action_settle").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_settle_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { database.dao().getAllDebtEntries().size == 2 }
        }
        composeTestRule.waitForIdle()

        // Now net == 0 -> settle button disappears; delete the settlement entry to restore net = 250
        val settleEntry = runBlocking {
            database.dao().getAllDebtEntries().first { it.note == "تسوية" }
        }
        composeTestRule.onNodeWithTag("delete_debt_entry_${settleEntry.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_delete_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { database.dao().getAllDebtEntries().size == 1 }
        }
        composeTestRule.waitForIdle()

        // Go back to people list, then back to Home
        composeTestRule.onNodeWithTag("person_detail_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debts_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debts_back_button").performClick()
        composeTestRule.waitForIdle()

        // Verify Home balance decreased from 1,000 to 750 EGP and debts card shows 250 EGP
        composeTestRule.onNodeWithTag("current_balance_value").assertTextContains("750", substring = true)
        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("home_debts_card"))
        composeTestRule.onNodeWithTag("home_debts_owed_to_me_value", useUnmergedTree = true)
            .assertTextContains("250", substring = true)

        // Toggle hide balances -> debts card values should be masked
        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("current_balance_card"))
        composeTestRule.onNodeWithTag("toggle_hide_balance_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("home_debts_card"))
        composeTestRule.onNodeWithTag("home_debts_owed_to_me_value", useUnmergedTree = true)
            .assertTextContains("••••", substring = true)

        val savedPerson = runBlocking { database.dao().getAllPeople().single() }
        assertEquals("كريم", savedPerson.name)
        assertTrue(runBlocking { database.dao().getAllDebtEntries().single().affectsBalance })
    }
}
