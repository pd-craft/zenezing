package com.dpcraft.zenezing.services.state.impl

import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.SetParameter
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("FunctionName")
class StoreResultsTests {
    @Test
    fun Results_DispatchedOnTheMainDispatcherInOrder() =
        runTest {
            val main = StandardTestDispatcher(testScheduler)
            val store = testStore(ParameterCatalogue.rows)
            backgroundScope.launch(main) { store.readResults() }
            val volume = ParameterCatalogue.find(ParameterCatalogue.rows, "master.volume")!!
            store.send(SetParameter(volume, -10f, ActionSource.Loader))
            store.send(SetParameter(ParameterId(-1), 0f, ActionSource.Loader))
            assertEquals(2f, store.state.value.base(volume)) // nothing runs until the main dispatcher does
            testScheduler.runCurrent()
            assertEquals(-10f, store.state.value.base(volume))
            assertEquals(2, store.actionLog.count)
            assertEquals(listOf(true, false), listOf(store.actionLog.isApplied(0), store.actionLog.isApplied(1)))
        }
}
