package com.thelukez.unsalted.ui.licenses

import com.thelukez.unsalted.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException

@OptIn(ExperimentalCoroutinesApi::class)
class LicensesViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private fun vm(open: (String) -> java.io.InputStream) =
        LicensesViewModel(LicenseTexts(open), main.dispatcher)

    @Test fun startsLoadingThenShowsBothTexts() = runTest(main.dispatcher) {
        val vm = vm { ByteArrayInputStream("text of $it".toByteArray()) }
        assertEquals(LicensesUiState.Loading, vm.state.value)
        advanceUntilIdle()
        val loaded = vm.state.value as LicensesUiState.Loaded
        assertEquals(listOf("text of licenses/jaudiotagger-notice.txt"), loaded.notice)
        assertEquals(listOf("text of licenses/lgpl-2.1.txt"), loaded.license)
    }

    @Test fun failedReadShowsFailedInsteadOfCrashing() = runTest(main.dispatcher) {
        val vm = vm { throw FileNotFoundException(it) }
        advanceUntilIdle()
        assertTrue(vm.state.value is LicensesUiState.Failed)
    }
}
