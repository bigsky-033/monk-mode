package com.bigsky033.monkmode.app

import com.bigsky033.monkmode.gymlog.data.WriteQueue
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class NotReadViewModelTest {
    @Test
    fun `the user hears of a failed read only once, although the app goes on asking`() = runTest {
        val writes = WriteQueue()
        val viewModel = NotReadViewModel(writes)
        assertFalse(viewModel.isNews.first())

        writes.tellOfFailedRead()
        assertTrue(viewModel.isNews.first())

        viewModel.close()
        writes.tellOfFailedRead()
        assertFalse(viewModel.isNews.first())
    }
}
