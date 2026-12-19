package app.grapheneos.apps.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.EditText
import androidx.core.view.MenuProvider
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.grapheneos.apps.BuildConfig
import app.grapheneos.apps.PackageStates
import app.grapheneos.apps.R
import app.grapheneos.apps.core.DeviceApkItem
import app.grapheneos.apps.core.DeviceApkScanner
import app.grapheneos.apps.core.ExternalApkInstaller
import app.grapheneos.apps.core.GitHubRepoTracker
import app.grapheneos.apps.core.RepoUpdateError
import app.grapheneos.apps.core.TrackedReleaseItem
import app.grapheneos.apps.core.mainHandler
import app.grapheneos.apps.databinding.MainScreenBinding
import app.grapheneos.apps.util.intent
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

open class MainScreen : PackageListFragment<MainScreenBinding>(), MenuProvider {
    override val menuXml = R.menu.main_screen_menu

    private enum class SourceTab { GRAPHENEOS, GITHUB, DEVICE }

    private var currentTab = SourceTab.GRAPHENEOS
    private lateinit var githubTracker: GitHubRepoTracker
    private lateinit var externalAdapter: ExternalAppListAdapter
    private var githubItems: List<TrackedReleaseItem> = emptyList()
    private var deviceItems: List<DeviceApkItem> = emptyList()

    private lateinit var sourceTabs: TabLayout
    private lateinit var externalList: RecyclerView
    private lateinit var addGithubFab: ExtendedFloatingActionButton
    private lateinit var storagePermissionBanner: MaterialButton

    override fun inflate(inflater: LayoutInflater, container: ViewGroup?, attach: Boolean) =
        MainScreenBinding.inflate(inflater, container, attach)

    override fun onViewsCreated(views: MainScreenBinding, savedInstanceState: Bundle?) {
        createListAdapter(views.appList)

        sourceTabs = views.root.findViewById(R.id.source_tabs)
        externalList = views.root.findViewById(R.id.external_list)
        addGithubFab = views.root.findViewById(R.id.add_github_fab)
        storagePermissionBanner = views.root.findViewById(R.id.storage_permission_banner)

        val isMain = this::class == MainScreen::class
        sourceTabs.isVisible = isMain

        githubTracker = GitHubRepoTracker(requireContext())
        githubItems = githubTracker.getConfiguredItems()

        externalAdapter = ExternalAppListAdapter(
            onActionClick = { row -> handleExternalAction(row) },
            onDeleteClick = { item ->
                githubTracker.removeItem(item)
                githubItems = githubTracker.getConfiguredItems()
                refreshGitHubTab()
            }
        )
        externalList.layoutManager = LinearLayoutManager(requireContext())
        externalList.adapter = externalAdapter

        sourceTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentTab = SourceTab.entries.getOrElse(tab.position) { SourceTab.GRAPHENEOS }
                onTabChanged()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        addGithubFab.setOnClickListener { showAddGitHubDialog() }

        storagePermissionBanner.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${requireContext().packageName}")
            )
            startActivity(intent)
        }

        views.swipeRefreshContainer.apply {
            setProgressBackgroundColorSchemeColor(
                MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface)
            )
            setColorSchemeColors(
                MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
            )
        }

        views.swipeRefreshContainer.setOnRefreshListener {
            triggerRefresh()
        }

        if (PackageStates.repo.isDummy) {
            val job = PackageStates.repoUpdateJob
            if (job != null) {
                mainHandler.post {
                    runBlocking {
                        try {
                            suppressRepoUpdateResultCallback = true
                            withTimeout(500) {
                                val error = job.await()
                                onRepoUpdateResult(error)
                            }
                        } catch (e: TimeoutCancellationException) {
                            views.swipeRefreshContainer.isRefreshing = true
                        } finally {
                            suppressRepoUpdateResultCallback = false
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (currentTab == SourceTab.DEVICE) {
            refreshDeviceTab()
        }
    }

    private fun triggerRefresh() {
        val views = views()
        views.swipeRefreshContainer.isRefreshing = true
        when (currentTab) {
            SourceTab.GRAPHENEOS -> {
                CoroutineScope(Dispatchers.Main).launch {
                    PackageStates.requestRepoUpdate(force = true, isManuallyRequested = true)
                }
            }
            SourceTab.GITHUB -> refreshGitHubTab()
            SourceTab.DEVICE -> refreshDeviceTab()
        }
    }

    private fun onTabChanged() {
        val views = views()
        val isRepoTab = currentTab == SourceTab.GRAPHENEOS
        views.appList.isVisible = isRepoTab
        externalList.isVisible = !isRepoTab
        addGithubFab.isVisible = currentTab == SourceTab.GITHUB
        storagePermissionBanner.isVisible =
            currentTab == SourceTab.DEVICE && !Environment.isExternalStorageManager()
        views.placeholderText.isVisible = false

        when (currentTab) {
            SourceTab.GRAPHENEOS -> updateList()
            SourceTab.GITHUB -> {
                externalAdapter.submitList(githubItems.map { ExternalRow.GitHubRow(it) })
                refreshGitHubTab()
            }
            SourceTab.DEVICE -> {
                externalAdapter.submitList(deviceItems.map { ExternalRow.DeviceRow(it) })
                refreshDeviceTab()
            }
        }
    }

    private fun refreshGitHubTab() {
        val views = views()
        viewLifecycleOwner.lifecycleScope.launch {
            githubItems = githubTracker.refreshAll(githubTracker.getConfiguredItems())
            if (currentTab == SourceTab.GITHUB) {
                externalAdapter.submitList(githubItems.map { ExternalRow.GitHubRow(it) })
                views.swipeRefreshContainer.isRefreshing = false
            }
        }
    }

    private fun refreshDeviceTab() {
        val views = views()
        storagePermissionBanner.isVisible =
            currentTab == SourceTab.DEVICE && !Environment.isExternalStorageManager()
        viewLifecycleOwner.lifecycleScope.launch {
            deviceItems = DeviceApkScanner.scan(requireContext())
            if (currentTab == SourceTab.DEVICE) {
                externalAdapter.submitList(deviceItems.map { ExternalRow.DeviceRow(it) })
                views.placeholderText.text = getString(R.string.no_device_apks_found)
                views.placeholderText.isVisible = deviceItems.isEmpty()
                views.swipeRefreshContainer.isRefreshing = false
            }
        }
    }

    private fun showAddGitHubDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            hint = getString(R.string.add_github_dialog_hint)
            setSingleLine()
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.add_github_dialog_title)
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.add) { _, _ ->
                val slug = githubTracker.addGitHubLink(input.text?.toString().orEmpty())
                if (slug == null) {
                    Snackbar.make(views().root, "Invalid GitHub or GitLab repo/release link", Snackbar.LENGTH_SHORT).show()
                } else {
                    githubItems = githubTracker.getConfiguredItems()
                    refreshGitHubTab()
                }
            }
            .show()
    }

    private fun handleExternalAction(row: ExternalRow) {
        when (row) {
            is ExternalRow.GitHubRow -> {
                val target = row.item
                githubItems = githubItems.map {
                    if (it.id == target.id) it.copy(isBusy = true) else it
                }
                externalAdapter.submitList(githubItems.map { ExternalRow.GitHubRow(it) })
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val apk = githubTracker.downloadApk(target)
                        ExternalApkInstaller.installApks(requireContext(), listOf(apk)) { ok, msg ->
                            mainHandler.post {
                                githubItems = githubTracker.getConfiguredItems()
                                refreshGitHubTab()
                                val text = if (ok) "${target.title} installed" else (msg ?: "Install failed")
                                Snackbar.make(views().root, text, Snackbar.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        githubItems = githubItems.map {
                            if (it.id == target.id) it.copy(isBusy = false, error = e.message) else it
                        }
                        externalAdapter.submitList(githubItems.map { ExternalRow.GitHubRow(it) })
                    }
                }
            }

            is ExternalRow.DeviceRow -> {
                val target = row.item
                deviceItems = deviceItems.map {
                    if (it.id == target.id) it.copy(isInstalling = true) else it
                }
                externalAdapter.submitList(deviceItems.map { ExternalRow.DeviceRow(it) })
                ExternalApkInstaller.installApks(requireContext(), target.apkFiles) { ok, msg ->
                    mainHandler.post {
                        deviceItems = deviceItems.map {
                            if (it.id == target.id) it.copy(isInstalling = false) else it
                        }
                        if (currentTab == SourceTab.DEVICE) {
                            externalAdapter.submitList(deviceItems.map { ExternalRow.DeviceRow(it) })
                        }
                        val text = if (ok) "${target.title} installed" else (msg ?: "Install failed")
                        Snackbar.make(views().root, text, Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private var suppressRepoUpdateResultCallback = false
    private var shownRepoErrorUpdateDialog = false

    override fun onRepoUpdateResult(error: RepoUpdateError?) {
        if (suppressRepoUpdateResultCallback) {
            return
        }
        val views = views()
        if (currentTab != SourceTab.GRAPHENEOS) {
            views.swipeRefreshContainer.isRefreshing = false
            return
        }
        val isDummyRepo = PackageStates.repo.isDummy
        val showPlaceholder = isDummyRepo && error != null
        views.placeholderText.text = getString(R.string.main_screen_unable_to_fetch_app_list_initial)
        views.placeholderText.isVisible = showPlaceholder
        views.appList.isInvisible = showPlaceholder
        views.swipeRefreshContainer.isRefreshing = false

        if (error == null) {
            return
        }

        if ((isDummyRepo && !shownRepoErrorUpdateDialog) || error.isNotable()) {
            shownRepoErrorUpdateDialog = true
            ErrorDialog.show(this, error)
        } else if (error.wasUpdateManuallyRequested) {
            Snackbar.make(views.root, R.string.unable_to_fetch_app_list, Snackbar.LENGTH_SHORT).run {
                setAction(R.string.snackbar_action_details) { _ ->
                    ErrorDialog.show(this@MainScreen, error)
                }
                show()
            }
        }
    }

    override fun updateList() {
        val list = packages.values.filter {
            if (this::class == MainScreen::class) {
                it.rPackage.common.isTopLevel
            } else {
                true
            }
        }.sortedWith { a, b ->
            val pkg1 = a.rPackage
            val pkg2 = b.rPackage
            var res = pkg1.source.compareTo(pkg2.source)
            if (res == 0) {
                res = pkg1.label.compareTo(pkg2.label)
            }
            res
        }

        listAdapter.updateList(list)
    }

    override fun onNumberOfOutdatedPackagesChanged(value: Int) {
        requireActivity().invalidateMenu()
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
        super.onCreateMenu(menu, menuInflater)

        if (PackageStates.numberOfOutdatedPackages == 0) {
            menu.removeItem(R.id.updates_screen)
        }

        if (BuildConfig.DEBUG) {
            newWindowMenuItem = menu.add("New window")
        }
    }

    private lateinit var newWindowMenuItem: MenuItem

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        if (menuItem.itemId == R.id.refresh_repo) {
            triggerRefresh()
            return true
        }
        if (BuildConfig.DEBUG) {
            if (newWindowMenuItem === menuItem) {
                val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
                startActivity(intent<MainActivity>().addFlags(flags))
                return true
            }
        }
        return super.onMenuItemSelected(menuItem)
    }
}
