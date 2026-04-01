package com.appcloner.ui.applist

import com.appcloner.data.model.InstalledApp
import com.appcloner.data.repository.AppRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppListViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var appRepository: AppRepository
    private lateinit var viewModel: AppListViewModel

    private val testApps = listOf(
        InstalledApp(
            packageName = "com.whatsapp",
            label = "WhatsApp",
            icon = null,
            versionName = "2.24.1",
            versionCode = 100,
            lastUpdateTime = 1000L,
            apkPath = "/data/app/com.whatsapp/base.apk"
        ),
        InstalledApp(
            packageName = "com.instagram.android",
            label = "Instagram",
            icon = null,
            versionName = "300.0",
            versionCode = 300,
            lastUpdateTime = 2000L,
            apkPath = "/data/app/com.instagram.android/base.apk"
        ),
        InstalledApp(
            packageName = "com.spotify.music",
            label = "Spotify",
            icon = null,
            versionName = "8.9.0",
            versionCode = 890,
            lastUpdateTime = 3000L,
            apkPath = "/data/app/com.spotify.music/base.apk"
        )
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        appRepository = mockk()
        coEvery { appRepository.getInstalledApps() } returns testApps
        viewModel = AppListViewModel(appRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state loads all apps`() = runTest(testDispatcher) {
        // Collect the stateflow to activate it
        val collectJob = launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.apps.size)
        assertNull(state.error)

        collectJob.cancel()
    }

    @Test
    fun `search filters apps by label`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("whats")
        advanceTimeBy(500) // wait past debounce
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.apps.size)
        assertEquals("WhatsApp", state.apps[0].label)

        collectJob.cancel()
    }

    @Test
    fun `search filters apps by package name`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("instagram")
        advanceTimeBy(500)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.apps.size)
        assertEquals("com.instagram.android", state.apps[0].packageName)

        collectJob.cancel()
    }

    @Test
    fun `empty search shows all apps`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("whats")
        advanceTimeBy(500)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.apps.size)

        viewModel.onSearchQueryChanged("")
        advanceTimeBy(500)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.apps.size)

        collectJob.cancel()
    }

    @Test
    fun `search is case insensitive`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("SPOTIFY")
        advanceTimeBy(500)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.apps.size)
        assertEquals("Spotify", state.apps[0].label)

        collectJob.cancel()
    }

    @Test
    fun `search with no matches returns empty list`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("nonexistentapp")
        advanceTimeBy(500)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(0, state.apps.size)
        assertFalse(state.isLoading)

        collectJob.cancel()
    }

    @Test
    fun `error state when repository throws`() = runTest(testDispatcher) {
        coEvery { appRepository.getInstalledApps() } throws RuntimeException("Network error")

        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.error!!.contains("Network error"))

        collectJob.cancel()
    }

    @Test
    fun `refresh reloads apps`() = runTest(testDispatcher) {
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.apps.size)

        val updatedApps = testApps.take(1)
        coEvery { appRepository.getInstalledApps() } returns updatedApps

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.apps.size)

        collectJob.cancel()
    }
}
