package com.nuvora.boost.feature.history

import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.repository.HistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `filters history records sums reclaimed bytes and supports full history deletion`() = runTest {
        val backing = MutableStateFlow(
            listOf(
                HistoryRecord(1L, 1000L, HistoryEventType.DEVICE_SCAN, 84, 1_000_000L, 15_000_000L, 0L, 33f, "Scan 1", listOf("Rec A")),
                HistoryRecord(2L, 2000L, HistoryEventType.STORAGE_CLEANUP, 88, 1_100_000L, 15_500_000L, 500_000L, 33f, "Cleanup 1", listOf("Rec B"))
            )
        )
        val repo = object : HistoryRepository {
            override fun observeHistory(): Flow<List<HistoryRecord>> = backing
            override suspend fun addRecord(record: HistoryRecord) { backing.value = backing.value + record }
            override suspend fun deleteRecord(id: Long) { backing.value = backing.value.filterNot { it.id == id } }
            override suspend fun clearAllHistory() { backing.value = emptyList() }
        }

        val vm = HistoryViewModel(repo)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val initial = vm.uiState.first { it.records.size == 2 }
        assertEquals(500_000L, initial.totalReclaimedBytes)

        vm.setFilter(HistoryFilter.CLEANUPS)
        assertEquals(1, vm.uiState.value.records.size)

        vm.requestClearAll()
        assertTrue(vm.uiState.value.showClearConfirmation)
        vm.confirmClearAll()
        assertTrue(vm.uiState.value.records.isEmpty())

        job.cancel()
    }
}
