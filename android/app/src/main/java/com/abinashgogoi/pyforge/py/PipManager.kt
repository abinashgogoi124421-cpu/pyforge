package com.abinashgogoi.pyforge.py

import android.content.Context
import com.abinashgogoi.pyforge.core.Workspace
import org.json.JSONArray
import org.json.JSONObject

data class InstalledPackage(
    val name: String,
    val version: String,
    val summary: String,
    val license: String,
    val source: String,
    val location: String,
) {
    val bundled: Boolean get() = source == "bundled"
}

data class ReleaseVersion(val version: String, val installable: Boolean)

data class LookupResult(
    val ok: Boolean,
    val error: String? = null,
    val name: String = "",
    val version: String = "",
    val summary: String = "",
    val license: String = "",
    val home: String = "",
    val requiresPython: String = "",
    val installable: Boolean = false,
    val size: Long = 0,
    val filename: String = "",
    val note: String = "",
    val versions: List<ReleaseVersion> = emptyList(),
)

data class PlanPackage(
    val name: String,
    val version: String,
    val size: Long,
    val summary: String,
) {
    val title: String get() = "$name $version"
}

data class PlanResult(
    val ok: Boolean,
    val error: String? = null,
    val packages: List<PlanPackage> = emptyList(),
    val totalSize: Long = 0,
    val raw: String = "",
)

data class InstallResult(
    val ok: Boolean,
    val error: String? = null,
    val installed: List<String> = emptyList(),
    val log: List<String> = emptyList(),
)

data class SimpleResult(val ok: Boolean, val error: String? = null)

data class ExtrasInfo(
    val name: String,
    val title: String,
    val version: String,
    val summary: String,
    val size: Long,
    val supported: Boolean,
    val installed: Boolean,
    val installedVersion: String,
    val abi: String,
)

/**
 * Bridges the UI to pyforge_pip.py. All calls block; run them on Dispatchers.IO.
 */
class PipManager(
    private val context: Context,
    private val workspace: Workspace,
) {

    fun lookup(name: String, version: String? = null): LookupResult {
        val json = runCatching {
            if (version.isNullOrBlank()) {
                PyRuntime.callJson("pyforge_pip", "lookup_json", name.trim())
            } else {
                PyRuntime.callJson("pyforge_pip", "lookup_json", name.trim(), version)
            }
        }.getOrElse {
            return LookupResult(false, it.message ?: "Python runtime error")
        }
        return parseLookup(json)
    }

    fun resolve(name: String, version: String? = null): PlanResult {
        val json = runCatching {
            PyRuntime.callJson("pyforge_pip", "resolve_json", name.trim(), version ?: "")
        }.getOrElse {
            return PlanResult(false, it.message ?: "Python runtime error")
        }
        return parsePlan(json)
    }

    fun install(
        plan: PlanResult,
        onProgress: (name: String, done: Int, total: Int) -> Unit,
    ): InstallResult {
        if (!plan.ok) return InstallResult(false, plan.error ?: "Invalid plan")
        val progress = object {
            @Suppress("unused")
            fun progress(name: String, done: Int, total: Int) {
                onProgress(name, done, total)
            }
        }
        val json = runCatching {
            PyRuntime.callJson(
                "pyforge_pip",
                "install_json",
                plan.raw,
                workspace.siteDir.absolutePath,
                workspace.wheelCache.absolutePath,
                progress,
            )
        }.getOrElse {
            return InstallResult(false, it.message ?: "Python runtime error")
        }
        return runCatching {
            val root = JSONObject(json)
            if (!root.optBoolean("ok", false)) {
                InstallResult(false, root.optString("error", "Install failed"), log = stringList(root.optJSONArray("log")))
            } else {
                val names = mutableListOf<String>()
                root.optJSONArray("installed")?.let { array ->
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        names.add("${item.optString("name")} ${item.optString("version")}")
                    }
                }
                InstallResult(true, installed = names, log = stringList(root.optJSONArray("log")))
            }
        }.getOrElse { InstallResult(false, it.message ?: "Could not parse install result") }
    }

    fun uninstall(name: String): SimpleResult {
        val json = runCatching {
            PyRuntime.callJson(
                "pyforge_pip",
                "uninstall_json",
                name,
                workspace.siteDir.absolutePath,
            )
        }.getOrElse { return SimpleResult(false, it.message) }
        return runCatching {
            val root = JSONObject(json)
            SimpleResult(root.optBoolean("ok", false), root.optString("error").takeIf { it.isNotBlank() })
        }.getOrElse { SimpleResult(false, it.message) }
    }

    fun installed(): List<InstalledPackage> {
        val json = runCatching {
            PyRuntime.callJson("pyforge_pip", "list_json", workspace.siteDir.absolutePath)
        }.getOrElse { return emptyList() }
        return runCatching {
            val root = JSONObject(json)
            val array = root.optJSONArray("packages") ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        InstalledPackage(
                            name = item.optString("name"),
                            version = item.optString("version"),
                            summary = item.optString("summary"),
                            license = item.optString("license"),
                            source = item.optString("source"),
                            location = item.optString("location"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearCache() {
        runCatching { PyRuntime.callJson("pyforge_pip", "clear_cache_json", workspace.wheelCache.absolutePath) }
    }

    // ------------------------------------------------------------ ML extras
    fun extras(abi: String): List<ExtrasInfo> {
        val json = runCatching {
            PyRuntime.callJson("pyforge_pip", "extras_json", workspace.siteDir.absolutePath, abi)
        }.getOrElse { return emptyList() }
        return runCatching {
            val root = JSONObject(json)
            val array = root.optJSONArray("extras") ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        ExtrasInfo(
                            name = item.optString("name"),
                            title = item.optString("title"),
                            version = item.optString("version"),
                            summary = item.optString("summary"),
                            size = item.optLong("size"),
                            supported = item.optBoolean("supported"),
                            installed = item.optBoolean("installed"),
                            installedVersion = item.optString("installedVersion"),
                            abi = item.optString("abi"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun installExtras(name: String, abi: String): InstallResult {
        val json = runCatching {
            PyRuntime.callJson(
                "pyforge_pip",
                "install_extras_json",
                name,
                workspace.siteDir.absolutePath,
                workspace.wheelCache.absolutePath,
                abi,
            )
        }.getOrElse { return InstallResult(false, it.message ?: "Python runtime error") }
        return runCatching {
            val root = JSONObject(json)
            InstallResult(
                ok = root.optBoolean("ok", false),
                error = root.optString("error").takeIf { it.isNotBlank() },
                log = stringList(root.optJSONArray("log")),
            )
        }.getOrElse { InstallResult(false, it.message ?: "Could not parse extras result") }
    }

    fun removeExtras(name: String): SimpleResult {
        val json = runCatching {
            PyRuntime.callJson("pyforge_pip", "remove_extras_json", name, workspace.siteDir.absolutePath)
        }.getOrElse { return SimpleResult(false, it.message) }
        return runCatching {
            val root = JSONObject(json)
            SimpleResult(root.optBoolean("ok", false), root.optString("error").takeIf { it.isNotBlank() })
        }.getOrElse { SimpleResult(false, it.message) }
    }

    private fun parseLookup(json: String): LookupResult {
        return runCatching {
            val root = JSONObject(json)
            if (!root.optBoolean("ok", false)) {
                return LookupResult(false, root.optString("error", "Lookup failed"))
            }
            val versions = mutableListOf<ReleaseVersion>()
            root.optJSONArray("versions")?.let { array ->
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    versions.add(ReleaseVersion(item.optString("version"), item.optBoolean("installable")))
                }
            }
            LookupResult(
                ok = true,
                name = root.optString("name"),
                version = root.optString("version"),
                summary = root.optString("summary"),
                license = root.optString("license"),
                home = root.optString("home"),
                requiresPython = root.optString("requires_python"),
                installable = root.optBoolean("installable", false),
                size = root.optLong("size"),
                filename = root.optString("filename"),
                note = root.optString("note"),
                versions = versions,
            )
        }.getOrElse { LookupResult(false, it.message ?: "Could not parse PyPI response") }
    }

    private fun parsePlan(json: String): PlanResult {
        return runCatching {
            val root = JSONObject(json)
            if (!root.optBoolean("ok", false)) {
                return PlanResult(false, root.optString("error", "Resolve failed"), raw = json)
            }
            val packages = mutableListOf<PlanPackage>()
            root.optJSONArray("packages")?.let { array ->
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    packages.add(
                        PlanPackage(
                            name = item.optString("name"),
                            version = item.optString("version"),
                            size = item.optLong("size"),
                            summary = item.optString("summary"),
                        )
                    )
                }
            }
            PlanResult(
                ok = true,
                packages = packages,
                totalSize = root.optLong("total_size"),
                raw = json,
            )
        }.getOrElse { PlanResult(false, it.message ?: "Could not parse plan", raw = json) }
    }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until array.length()) list.add(array.optString(i))
        return list
    }
}
