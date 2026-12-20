package com.xiaoye.backuptoolkit.model

import org.json.JSONArray
import org.json.JSONObject

data class DeviceSnapshot(
    val model: String = "",
    val brand: String = "",
    val androidVersion: String = "",
    val sdk: Int = 0,
    val fingerprint: String = "",
    val rootFlavor: String = "",
)

data class AidInfo(
    val uid: Int = -1,
    val aidLabel: String = "",
    val gids: List<Int> = emptyList(),
    val sharedUserId: String? = null,
    val seInfo: String = "",
    val seContext: String = "",
    val ssaid: String? = null,
    val ssaidSettingId: String? = null,
    val dataDirContext: String? = null,
) {
    val valid: Boolean get() = uid >= 10000
    fun toJson(): JSONObject = JSONObject().apply {
        put("uid", uid); put("aidLabel", aidLabel); put("gids", JSONArray(gids))
        put("sharedUserId", sharedUserId); put("seInfo", seInfo); put("seContext", seContext)
        put("ssaid", ssaid); put("ssaidSettingId", ssaidSettingId); put("dataDirContext", dataDirContext)
    }
    companion object {
        fun from(o: JSONObject?) = AidInfo(
            uid = o?.optInt("uid", -1) ?: -1,
            aidLabel = o?.optString("aidLabel", "") ?: "",
            gids = o?.optJSONArray("gids")?.toIntList() ?: emptyList(),
            sharedUserId = o?.optNullable("sharedUserId"),
            seInfo = o?.optString("seInfo", "") ?: "",
            seContext = o?.optString("seContext", "") ?: "",
            ssaid = o?.optNullable("ssaid"),
            ssaidSettingId = o?.optNullable("ssaidSettingId"),
            dataDirContext = o?.optNullable("dataDirContext"),
        )
    }
}

data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val uid: Int,
    val aidLabel: String,
    val apkPath: String,
    val dataDir: String,
    val isSystem: Boolean,
    val seContext: String = "",
    val ssaid: String? = null,
    val dataSizeBytes: Long = 0,
    val versionCount: Int = 0,
    val lastBackupTime: Long = 0,
)

data class ExtraPath(
    val path: String,
    val reason: String,
    val sizeBytes: Long = 0,
    val included: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("path", path); put("reason", reason); put("sizeBytes", sizeBytes); put("included", included)
    }
    companion object {
        fun from(o: JSONObject) = ExtraPath(
            path = o.optString("path"), reason = o.optString("reason"),
            sizeBytes = o.optLong("sizeBytes"), included = o.optBoolean("included", true),
        )
    }
}

data class BackupOptions(
    val includeApk: Boolean = true,
    val includeInternal: Boolean = true,
    val includeDeviceProtected: Boolean = true,
    val includeExternal: Boolean = true,
    val includeObb: Boolean = true,
    val includeDiscoveredExtra: Boolean = true,
    val includeSsaid: Boolean = true,
    val includeKeystoreSnapshot: Boolean = false,
    val forceStop: Boolean = true,
    val excludeCache: Boolean = false,
    val compressionLevel: Int = 6,
    val scanDepth: Int = 5,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("includeApk", includeApk); put("includeInternal", includeInternal)
        put("includeDeviceProtected", includeDeviceProtected); put("includeExternal", includeExternal)
        put("includeObb", includeObb); put("includeDiscoveredExtra", includeDiscoveredExtra)
        put("includeSsaid", includeSsaid); put("includeKeystoreSnapshot", includeKeystoreSnapshot)
        put("forceStop", forceStop); put("excludeCache", excludeCache)
        put("compressionLevel", compressionLevel); put("scanDepth", scanDepth)
    }
    companion object {
        fun from(o: JSONObject?) = BackupOptions(
            includeApk = o?.optBoolean("includeApk", true) ?: true,
            includeInternal = o?.optBoolean("includeInternal", true) ?: true,
            includeDeviceProtected = o?.optBoolean("includeDeviceProtected", true) ?: true,
            includeExternal = o?.optBoolean("includeExternal", true) ?: true,
            includeObb = o?.optBoolean("includeObb", true) ?: true,
            includeDiscoveredExtra = o?.optBoolean("includeDiscoveredExtra", true) ?: true,
            includeSsaid = o?.optBoolean("includeSsaid", true) ?: true,
            includeKeystoreSnapshot = o?.optBoolean("includeKeystoreSnapshot", false) ?: false,
            forceStop = o?.optBoolean("forceStop", true) ?: true,
            excludeCache = o?.optBoolean("excludeCache", false) ?: false,
            compressionLevel = o?.optInt("compressionLevel", 6) ?: 6,
            scanDepth = o?.optInt("scanDepth", 5) ?: 5,
        )
    }
}

data class RestoreOptions(
    val restoreApk: Boolean = true,
    val restoreData: Boolean = true,
    val restoreAid: Boolean = true,
    val restoreSsaid: Boolean = true,
    val restoreSelinux: Boolean = true,
    val restoreExtraPaths: Boolean = true,
    val restoreKeystoreSnapshot: Boolean = false,
    val clearBeforeRestore: Boolean = true,
    val launchAfter: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("restoreApk", restoreApk); put("restoreData", restoreData); put("restoreAid", restoreAid)
        put("restoreSsaid", restoreSsaid); put("restoreSelinux", restoreSelinux)
        put("restoreExtraPaths", restoreExtraPaths); put("restoreKeystoreSnapshot", restoreKeystoreSnapshot)
        put("clearBeforeRestore", clearBeforeRestore); put("launchAfter", launchAfter)
    }
    companion object {
        fun from(o: JSONObject?) = RestoreOptions(
            restoreApk = o?.optBoolean("restoreApk", true) ?: true,
            restoreData = o?.optBoolean("restoreData", true) ?: true,
            restoreAid = o?.optBoolean("restoreAid", true) ?: true,
            restoreSsaid = o?.optBoolean("restoreSsaid", true) ?: true,
            restoreSelinux = o?.optBoolean("restoreSelinux", true) ?: true,
            restoreExtraPaths = o?.optBoolean("restoreExtraPaths", true) ?: true,
            restoreKeystoreSnapshot = o?.optBoolean("restoreKeystoreSnapshot", false) ?: false,
            clearBeforeRestore = o?.optBoolean("clearBeforeRestore", true) ?: true,
            launchAfter = o?.optBoolean("launchAfter", false) ?: false,
        )
    }
}

data class ArchiveEntry(
    val fileName: String,
    val kind: String, // apk | user | user_de | external | obb | extra | keystore
    val bytes: Long,
    val sha256: String,
    val entryCount: Int,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("fileName", fileName); put("kind", kind); put("bytes", bytes)
        put("sha256", sha256); put("entryCount", entryCount)
    }
    companion object {
        fun from(o: JSONObject) = ArchiveEntry(
            fileName = o.optString("fileName"), kind = o.optString("kind"),
            bytes = o.optLong("bytes"), sha256 = o.optString("sha256"),
            entryCount = o.optInt("entryCount"),
        )
    }
}

data class BackupVersion(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val versionCode: Long,
    val note: String = "",
    val createdAt: Long = 0,
    val device: DeviceSnapshot = DeviceSnapshot(),
    val aid: AidInfo = AidInfo(),
    val options: BackupOptions = BackupOptions(),
    val archives: List<ArchiveEntry> = emptyList(),
    val extraPaths: List<ExtraPath> = emptyList(),
    val totalBytes: Long = 0,
    val entryCount: Int = 0,
    val status: String = "ok",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("packageName", packageName); put("appLabel", appLabel)
        put("versionName", versionName); put("versionCode", versionCode); put("note", note)
        put("createdAt", createdAt)
        put("device", JSONObject().apply {
            put("model", device.model); put("brand", device.brand); put("androidVersion", device.androidVersion)
            put("sdk", device.sdk); put("fingerprint", device.fingerprint); put("rootFlavor", device.rootFlavor)
        })
        put("aid", aid.toJson()); put("options", options.toJson())
        put("archives", JSONArray(archives.map { it.toJson() }))
        put("extraPaths", JSONArray(extraPaths.map { it.toJson() }))
        put("totalBytes", totalBytes); put("entryCount", entryCount); put("status", status)
    }
    companion object {
        fun from(o: JSONObject): BackupVersion {
            val d = o.optJSONObject("device")
            return BackupVersion(
                id = o.optString("id"), packageName = o.optString("packageName"),
                appLabel = o.optString("appLabel"), versionName = o.optString("versionName"),
                versionCode = o.optLong("versionCode"), note = o.optString("note"),
                createdAt = o.optLong("createdAt"),
                device = DeviceSnapshot(
                    model = d?.optString("model", "") ?: "", brand = d?.optString("brand", "") ?: "",
                    androidVersion = d?.optString("androidVersion", "") ?: "", sdk = d?.optInt("sdk", 0) ?: 0,
                    fingerprint = d?.optString("fingerprint", "") ?: "", rootFlavor = d?.optString("rootFlavor", "") ?: "",
                ),
                aid = AidInfo.from(o.optJSONObject("aid")),
                options = BackupOptions.from(o.optJSONObject("options")),
                archives = o.optJSONArray("archives")?.toObjects { ArchiveEntry.from(it) } ?: emptyList(),
                extraPaths = o.optJSONArray("extraPaths")?.toObjects { ExtraPath.from(it) } ?: emptyList(),
                totalBytes = o.optLong("totalBytes"), entryCount = o.optInt("entryCount"),
                status = o.optString("status", "ok"),
            )
        }
    }
}

data class AppIndex(
    val packageName: String,
    var appLabel: String,
    val versions: MutableList<BackupVersion> = mutableListOf(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName); put("appLabel", appLabel)
        put("versions", JSONArray(versions.map { it.toJson() }))
    }
    companion object {
        fun from(o: JSONObject) = AppIndex(
            packageName = o.optString("packageName"), appLabel = o.optString("appLabel"),
            versions = o.optJSONArray("versions")?.toObjects { BackupVersion.from(it) }?.toMutableList()
                ?: mutableListOf(),
        )
    }
}

data class OperationLog(
    val id: String,
    val kind: String, // backup | restore | note | delete | aid
    val packageName: String,
    val versionId: String = "",
    val startedAt: Long,
    val finishedAt: Long = 0,
    val success: Boolean = false,
    val message: String = "",
    val details: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("kind", kind); put("packageName", packageName); put("versionId", versionId)
        put("startedAt", startedAt); put("finishedAt", finishedAt); put("success", success)
        put("message", message); put("details", details)
    }
    companion object {
        fun from(o: JSONObject) = OperationLog(
            id = o.optString("id"), kind = o.optString("kind"), packageName = o.optString("packageName"),
            versionId = o.optString("versionId"), startedAt = o.optLong("startedAt"),
            finishedAt = o.optLong("finishedAt"), success = o.optBoolean("success"),
            message = o.optString("message"), details = o.optString("details"),
        )
    }
}

data class TaskProgress(
    val id: String,
    val title: String,
    val stage: String = "",
    val current: Int = 0,
    val total: Int = 0,
    val message: String = "",
    val running: Boolean = true,
    val success: Boolean = false,
) {
    val percent: Int get() = if (total > 0) (current * 100 / total).coerceIn(0, 100) else 0
}

fun JSONArray.toIntList(): List<Int> = (0 until length()).map { optInt(it) }
fun <T> JSONArray.toObjects(mapper: (JSONObject) -> T): List<T> = (0 until length()).mapNotNull {
    optJSONObject(it)?.let(mapper)
}
fun JSONObject.optNullable(key: String): String? {
    if (isNull(key)) return null
    val v = optString(key, "")
    return v.ifEmpty { null }
}
