package dev.soupslurpr.appverifier.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import dev.soupslurpr.appverifier.data.Hashes
import dev.soupslurpr.appverifier.data.InternalDatabaseInfo
import dev.soupslurpr.appverifier.data.UserDatabaseEntry
import dev.soupslurpr.appverifier.data.VerificationInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class AppListUiState(
    val installedPackages: List<PackageInfo> = emptyList(),
    val appDataMap: Map<String, AppListData> = emptyMap(),
    val isLoading: Boolean = true,
)

class AppListViewModel(
    application: Application,
    private val getHashesFromPackageInfo: (PackageInfo, PackageManager) -> Hashes,
    private val getInternalDatabaseInfoFromVerificationInfo: (VerificationInfo) -> InternalDatabaseInfo,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(AppListUiState())
    val uiState: StateFlow<AppListUiState> = _uiState.asStateFlow()

    private val appDataCache = object : LruCache<String, AppListData>(256) {
        override fun sizeOf(packageName: String, appData: AppListData): Int = 1
    }

    suspend fun load(sharedFilteredEntries: List<UserDatabaseEntry>?, forceRefresh: Boolean = false) {
        _uiState.value = _uiState.value.copy(isLoading = true)
        if (forceRefresh) appDataCache.evictAll()

        val app = getApplication<Application>()
        val packageManager = app.packageManager
        val packages = withContext(Dispatchers.IO) {
            packageManager.getInstalledPackages(0)
                .filter { (it.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) ?: 0) == 0 }
        }

        val packagesToLoad = if (sharedFilteredEntries != null) {
            val filterNames = sharedFilteredEntries.map { it.packageName }.toSet()
            packages.filter { it.packageName in filterNames }
        } else {
            packages
        }

        val allCached = packagesToLoad.all { pkg ->
            pkg.packageName == app.packageName || appDataCache.get(pkg.packageName) != null
        }
        if (allCached) {
            _uiState.value = AppListUiState(
                installedPackages = packages,
                appDataMap = packagesToLoad.mapNotNull { pkg ->
                    if (pkg.packageName == app.packageName) return@mapNotNull null
                    appDataCache.get(pkg.packageName)?.let { pkg.packageName to it }
                }.toMap(),
                isLoading = false,
            )
            return
        }

        val appDataMap = withContext(Dispatchers.Default) {
            packagesToLoad.mapNotNull { pkg ->
                if (pkg.packageName == app.packageName) return@mapNotNull null
                val appData = appDataCache.get(pkg.packageName) ?: run {
                    val packageInfo = try {
                        packageManager.getPackageInfo(pkg.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    } catch (_: Exception) {
                        return@mapNotNull null
                    }
                    val hashes = getHashesFromPackageInfo(packageInfo, packageManager)
                    val name = packageInfo.applicationInfo?.let {
                        packageManager.getApplicationLabel(it).toString()
                    } ?: pkg.packageName
                    val internalDbInfo = getInternalDatabaseInfoFromVerificationInfo(
                        VerificationInfo(pkg.packageName, hashes)
                    )
                    AppListData(hashes, name, internalDbInfo).also {
                        appDataCache.put(pkg.packageName, it)
                    }
                }
                pkg.packageName to appData
            }.toMap()
        }

        _uiState.value = AppListUiState(
            installedPackages = packages,
            appDataMap = appDataMap,
            isLoading = false,
        )
    }

    class Factory(
        private val application: Application,
        private val getHashesFromPackageInfo: (PackageInfo, PackageManager) -> Hashes,
        private val getInternalDatabaseInfoFromVerificationInfo: (VerificationInfo) -> InternalDatabaseInfo,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AppListViewModel::class.java)) {
                return AppListViewModel(
                    application,
                    getHashesFromPackageInfo,
                    getInternalDatabaseInfoFromVerificationInfo,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
