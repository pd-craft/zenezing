package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.ChangeSubscriber
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@Suppress("FunctionName")
class StoreResultsTests {
    @Test
    fun Results_DispatchedOnTheMainDispatcherInOrder() =
        runTest {
            val main = StandardTestDispatcher(testScheduler)
            val store = testStore(ParameterCatalogue.rows, failures = {}, checksState = false)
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

    @Test
    fun Results_AFailedOneIsReported_AndTheNextOneApplies() =
        runTest {
            val main = StandardTestDispatcher(testScheduler)
            val failures = ArrayList<Exception>()
            var isMain = false
            // The first result fails in its dispatch, the second in a subscriber.
            val store = testStore(ParameterCatalogue.rows, mainThreadCheck = { isMain.also { isMain = true } }, failures = failures::add)
            val volume = ParameterCatalogue.find(ParameterCatalogue.rows, "master.volume")!!
            store.subscribe(
                object : ChangeSubscriber {
                    override fun onParameterChanged(id: ParameterId, state: State) {
                        if (state.base(volume) == -11f) error("subscriber")
                    }

                    override fun onBankChanged(state: State) = Unit
                },
            )
            backgroundScope.launch(main) { store.readResults() }
            for (value in listOf(-10f, -11f, -12f)) store.send(SetParameter(volume, value, ActionSource.Loader))
            testScheduler.runCurrent()
            assertEquals(-12f, store.state.value.base(volume))
            assertEquals(2, failures.size)
            assertEquals("subscriber", failures.last().message)
            assertFalse(store.isDirty)
        }
}
