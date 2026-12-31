package com.savings.tracker

import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.settings.SettingsRepositoryImpl
import com.savings.tracker.domain.model.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Host-only. All application files, Room and preferences live in Robolectric's sandbox. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h960dp")
class SavingsJourneyTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Before fun chooseIndonesian() {
        val settings = SettingsRepositoryImpl(RuntimeEnvironment.getApplication())
        runBlocking { settings.setLanguage(AppLanguage.INDONESIAN) }
    }

    private fun find(matcher: SemanticsMatcher, index: Int = 0): SemanticsNodeInteraction {
        try {
            ui.waitUntil(timeoutMillis = 6_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().size > index }
        } catch (e: ComposeTimeoutException) {
            val roots = ui.onAllNodes(isRoot())
            val tree = roots.fetchSemanticsNodes().indices.joinToString("\n") { roots[it].printToString() }
            throw AssertionError("Missing " + matcher.description + "\n" + tree, e)
        }
        return ui.onAllNodes(matcher)[index]
    }

    private fun tap(text: String) = find(hasText(text) and hasClickAction() and !hasSetTextAction()).performClick()
    private fun icon(label: String) = find(hasContentDescription(label)).performClick()
    private fun field(index: Int, value: String) = find(hasSetTextAction(), index).performTextReplacement(value)

    @Test fun createBothCurrenciesMoveMoneyReverseArchiveAndReturn() {
        ActivityScenario.launch(MainActivity::class.java).use {
            icon("Buat tujuan")
            field(0, "Lokal")
            field(1, "1.00.000")
            find(hasText("Gunakan kelompok tiga digit", substring = true)).assertIsDisplayed()
            find(hasText("Simpan")).assertIsNotEnabled()
            field(1, "1.000.000")
            tap("Simpan")
            find(hasText("Total tabungan"))
            tap("Lokal")
            tap("Uang masuk")
            field(0, "-50000")
            find(hasText("Simpan")).assertIsNotEnabled()
            field(0, "10.000")
            tap("Simpan")
            find(hasText("Rp 10.000"))
            icon("Kembali")
            icon("Buat tujuan")
            field(0, "Travel")
            tap("USD ($)")
            field(1, "12,999")
            find(hasText("Gunakan rupiah bulat", substring = true)).assertIsDisplayed()
            find(hasText("Simpan")).assertIsNotEnabled()
            field(1, "150,99")
            tap("Simpan")
            find(hasText("Total tabungan"))
            tap("Travel")
            tap("Uang masuk")
            field(0, "10,50")
            tap("Simpan")
            find(hasText("$10,50"))
            tap("Uang keluar")
            field(0, "0,50")
            tap("Simpan")
            find(hasText("$10,00"))
            find(hasContentDescription("Balik transaksi")).performScrollTo().performClick()
            tap("Balik")
            find(hasText("$10,50"))
            icon("Tindakan lainnya")
            find(hasContentDescription("Arsipkan")).performSemanticsAction(SemanticsActions.OnClick)
            find(hasText("Arsipkan tujuan?"))
            tap("Arsipkan")
            find(hasText("Diarsipkan"))
            icon("Tindakan lainnya")
            find(hasContentDescription("Aktifkan kembali")).performSemanticsAction(SemanticsActions.OnClick)
            find(hasText("Aktifkan tujuan kembali?"))
            tap("Aktifkan kembali")
            find(hasText("Uang masuk") and hasClickAction() and isEnabled()).assertIsEnabled()
            icon("Kembali")
            find(hasText("Total tabungan"))
            find(hasText("$10,50")).assertIsDisplayed()
            find(hasText("Rp 10.000")).assertIsDisplayed()
        }
    }

    @Test fun repeatNavigationAndRecreateWithAnUnfinishedDraft() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            repeat(3) {
                find(hasText("Belum ada tujuan"))
                tap("Riwayat")
                find(hasText("Riwayat"))
                tap("Beranda")
            }
            icon("Buat tujuan")
            field(0, "Draft")
            tap("USD ($)")
            field(1, "123,45")
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            scenario.recreate()
            find(hasText("Draft") and hasSetTextAction())
            find(hasText("123,45") and hasSetTextAction())
            find(hasText("Simpan")).assertIsEnabled()
            icon("Kembali")
            find(hasText("Belum ada tujuan"))
        }
    }

    @Test fun renameAnOverdueGoal() {
        val app = RuntimeEnvironment.getApplication() as SavingsApplication
        runBlocking { app.verifyLedger() } // Wait for the disposable schema before seeding.
        SQLiteDatabase.openDatabase(app.getDatabasePath(SavingsDatabase.NAME).path, null, 0).use { db ->
            db.execSQL("""INSERT INTO savings_goals
                (id,name,target_amount,current_amount,deadline_epoch_day,is_archived,created_at,updated_at,currency)
                VALUES ('legacy-date','Past',1000,0,0,0,1,1,'IDR')""")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Past")
            icon("Tindakan lainnya")
            tap("Edit")
            field(0, "Renamed")
            find(hasText("Simpan")).assertIsEnabled()
            tap("Simpan")
            find(hasText("Renamed") and !hasSetTextAction()).assertIsDisplayed()
            icon("Kembali")
            find(hasText("Renamed") and hasClickAction())
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun languageThemeAndEnglishValidationAtNarrowWidth() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Pengaturan")
            tap("Gelap")
            find(hasText("English") and hasClickAction()).performScrollTo().performClick()
            find(hasText("Dark") and hasClickAction()).performScrollTo().assertIsDisplayed()
            tap("Light")
            tap("Home")
            icon("Create goal")
            field(0, "Trip")
            field(1, "12.50")
            find(hasText("Use whole rupiah", substring = true)).performScrollTo().assertIsDisplayed()
            find(hasText("Save")).assertIsNotEnabled()
            tap("USD ($)")
            find(hasText("Save")).assertIsEnabled()
        }
    }
}
