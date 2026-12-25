package com.shuangxingguidao.game.data

import com.shuangxingguidao.game.core.i18n

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.shuangxingguidao.game.core.AppLanguage
import com.shuangxingguidao.game.core.BuiltinLevels
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.core.LEVEL_SCHEMA
import com.shuangxingguidao.game.core.ScenarioDef
import com.shuangxingguidao.game.core.Validation
import com.shuangxingguidao.game.core.newId
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class HintOrbitStyle { ORBIT, PREVIEW }

data class AppSettings(
    var musicOn: Boolean = true,
    var sfxOn: Boolean = true,
    var gridDefault: Boolean = true,
    var reduceMotion: Boolean = false,
    var darkTheme: Boolean = false,
    var showGravityFields: Boolean = true,
    var starTextureFile: String? = null,
    var planetTextureFile: String? = null,
    var hintOrbitStyle: HintOrbitStyle = HintOrbitStyle.ORBIT,
    var trailSeconds: Double = 4.0,
    var language: AppLanguage = AppLanguage.ZH,
) {
    fun toJson(): JSONObject = JSONObject().put("musicOn", musicOn).put("sfxOn", sfxOn)
        .put("gridDefault", gridDefault).put("reduceMotion", reduceMotion)
        .put("darkTheme", darkTheme).put("showGravityFields", showGravityFields)
        .put("starTextureFile", starTextureFile).put("planetTextureFile", planetTextureFile)
        .put("hintOrbitStyle", hintOrbitStyle.name)
        .put("trailSeconds", trailSeconds)
        .put("language", language.name)

    companion object {
        fun fromJson(o: JSONObject?): AppSettings = AppSettings(
            musicOn = o?.optBoolean("musicOn", true) ?: true,
            sfxOn = o?.optBoolean("sfxOn", true) ?: true,
            gridDefault = o?.optBoolean("gridDefault", true) ?: true,
            reduceMotion = o?.optBoolean("reduceMotion", false) ?: false,
            darkTheme = o?.optBoolean("darkTheme", false) ?: false,
            showGravityFields = o?.optBoolean("showGravityFields", true) ?: true,
            starTextureFile = o?.optString("starTextureFile")?.takeIf { it.isNotBlank() && it != "null" },
            planetTextureFile = o?.optString("planetTextureFile")?.takeIf { it.isNotBlank() && it != "null" },
            hintOrbitStyle = o?.optString("hintOrbitStyle")?.let { value ->
                runCatching { HintOrbitStyle.valueOf(value) }.getOrNull()
            } ?: HintOrbitStyle.ORBIT,
            trailSeconds = (o?.optDouble("trailSeconds", 4.0) ?: 4.0).coerceIn(0.5, 10.0),
            language = o?.optString("language")?.let { value -> runCatching { AppLanguage.valueOf(value) }.getOrNull() } ?: AppLanguage.ZH,
        )
    }
}

private const val MAX_ENDLESS_SAVES = 5
private val ENDLESS_SAVE_ORDER = compareByDescending<EndlessSave> { it.longestStableSeconds }
    .thenByDescending { it.elapsedTime }
    .thenByDescending { it.savedAt }

data class Profile(
    var unlockedCount: Int = 1,
    val completed: MutableSet<String> = mutableSetOf(),
    val bestTimes: MutableMap<String, Double> = mutableMapOf(),
    val longestStableTimes: MutableMap<String, Double> = mutableMapOf(),
    val endlessSaves: MutableMap<String, MutableList<EndlessSave>> = mutableMapOf(),
    var settings: AppSettings = AppSettings(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("unlockedCount", unlockedCount)
        .put("completed", JSONArray().apply { completed.forEach { put(it) } })
        .put("bestTimes", JSONObject().apply { bestTimes.forEach { (k, v) -> put(k, v) } })
        .put("longestStableTimes", JSONObject().apply { longestStableTimes.forEach { (k, v) -> put(k, v) } })
        .put("endlessSaves", JSONObject().apply {
            endlessSaves.forEach { (levelId, saves) ->
                put(levelId, JSONArray().apply { saves.forEach { put(it.toJson()) } })
            }
        })
        .put("settings", settings.toJson())

    companion object {
        fun fromJson(o: JSONObject?): Profile {
            if (o == null) return Profile()
            val done = mutableSetOf<String>()
            o.optJSONArray("completed")?.let { a -> for (i in 0 until a.length()) done.add(a.optString(i)) }
            val times = mutableMapOf<String, Double>()
            o.optJSONObject("bestTimes")?.let { t ->
                for (k in t.keys()) times[k] = t.optDouble(k)
            }
            val longest = mutableMapOf<String, Double>()
            o.optJSONObject("longestStableTimes")?.let { t ->
                for (k in t.keys()) longest[k] = t.optDouble(k)
            }
            for (id in done) {
                if (!longest.containsKey(id)) {
                    BuiltinLevels.byId(id)?.let { longest[id] = it.stableSeconds }
                }
            }
            val saves = mutableMapOf<String, MutableList<EndlessSave>>()
            o.optJSONObject("endlessSaves")?.let { obj ->
                for (levelId in obj.keys()) {
                    val arr = obj.optJSONArray(levelId) ?: continue
                    val list = mutableListOf<EndlessSave>()
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { EndlessSave.fromJson(it) }?.let { list.add(it) }
                    }
                    if (list.isNotEmpty()) saves[levelId] = list
                }
            }
            return Profile(
                unlockedCount = o.optInt("unlockedCount", 1).coerceIn(1, BuiltinLevels.levels.size),
                completed = done,
                bestTimes = times,
                longestStableTimes = longest,
                endlessSaves = saves,
                settings = AppSettings.fromJson(o.optJSONObject("settings")),
            )
        }
    }
}

data class BackupInfo(
    val kind: String,       // "config" or "data"
    val timestamp: Long,
    val reason: String,
    val file: File,
)

class OrbitStore(context: Context) {
    private val dir: File = context.applicationContext.filesDir
    private val profileFile = File(dir, "profile.json")
    private val devFile = File(dir, "dev_config.json")
    private val customFile = File(dir, "custom_levels.json")
    private val scenariosFile = File(dir, "scenarios.json")
    private val lastGoodFile = File(dir, "last_good_dev_config.json")
    private val bootMarker = File(dir, "dev_boot_pending.marker")
    private val backupDir = File(dir, "backups")
    val textures: TextureStore = TextureStore(context)

    var profile: Profile = Profile()
        private set
    var devConfig: DevConfig = DevConfig()
        private set
    val customLevels: MutableList<LevelDef> = mutableListOf()
    val scenarios: MutableList<ScenarioDef> = mutableListOf()
    private var bootWarningKey: String? = null
    val bootWarning: String? get() = bootWarningKey?.let { i18n(it) }
    var pendingConfigConfirm: Boolean = false
        private set
    var configEpoch: Long = 0
        private set
    var revision by mutableIntStateOf(0)
        private set

    init {
        backupDir.mkdirs()
        loadProfile()
        loadCustomLevels()
        loadScenarios()
        loadDevConfigWithBootGuard()
    }

    companion object {
        private var processBootChecked = false
    }

    private fun loadProfile() {
        profile = try {
            if (profileFile.exists()) Profile.fromJson(JSONObject(profileFile.readText())) else Profile()
        } catch (e: Exception) {
            bootWarningKey = "玩家数据文件损坏，已使用默认数据；可在开发模式恢复备份"
            Profile()
        }
    }

    private fun loadCustomLevels() {
        try {
            if (customFile.exists()) {
                val arr = JSONArray(customFile.readText())
                customLevels.clear()
                var migrated = false
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    if (obj.optInt("schema", 1) < LEVEL_SCHEMA) migrated = true
                    customLevels.add(LevelDef.fromJson(obj))
                }
                if (migrated) saveCustomLevels()
            }
        } catch (e: Exception) {
            bootWarningKey = "自定义关卡文件读取失败"
        }
    }

    private fun loadScenarios() {
        try {
            if (scenariosFile.exists()) {
                val arr = JSONArray(scenariosFile.readText())
                scenarios.clear()
                for (i in 0 until arr.length()) scenarios.add(ScenarioDef.fromJson(arr.getJSONObject(i)))
            }
        } catch (e: Exception) {
            bootWarningKey = "创造场景文件读取失败"
        }
    }

    private fun loadDevConfigWithBootGuard() {
        val guard = !processBootChecked
        processBootChecked = true
        if (guard && bootMarker.exists()) {
            val restored = readDevConfig(lastGoodFile)
            if (restored != null && Validation.validateDevConfig(restored).isEmpty()) {
                devConfig = restored
                bootWarningKey = "上次开发参数启动未确认，已自动回退到上一份可用配置"
            } else {
                devConfig = DevConfig()
                bootWarningKey = "上次开发参数启动未确认，已恢复默认参数"
            }
            bootMarker.delete()
            saveDevConfig()
            return
        }
        val loaded = readDevConfig(devFile)
        if (loaded != null) {
            val errs = Validation.validateDevConfig(loaded)
            if (errs.isEmpty()) devConfig = loaded
            else {
                devConfig = readDevConfig(lastGoodFile) ?: DevConfig()
                bootWarningKey = "开发参数不合法，已回退到上一份可用配置"
                saveDevConfig()
            }
        } else {
            devConfig = DevConfig()
        }
    }

    private fun readDevConfig(file: File): DevConfig? = try {
        if (file.exists()) DevConfig.fromJson(JSONObject(file.readText())) else null
    } catch (e: Exception) { null }

    private fun writeAtomic(file: File, text: String) {
        dir.mkdirs()
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun saveProfile() { writeAtomic(profileFile, profile.toJson().toString()); revision++ }
    private fun saveDevConfig() { writeAtomic(devFile, devConfig.toJson().toString()); revision++ }
    private fun saveCustomLevels() {
        val arr = JSONArray(); customLevels.forEach { arr.put(it.toJson()) }
        writeAtomic(customFile, arr.toString()); revision++
    }
    private fun saveScenarios() {
        val arr = JSONArray(); scenarios.forEach { arr.put(it.toJson()) }
        writeAtomic(scenariosFile, arr.toString()); revision++
    }

    fun settings(): AppSettings = profile.settings
    fun saveSettings() = saveProfile()
    fun tuning() = devConfig.toTuning()

    fun builtInIndex(id: String): Int = BuiltinLevels.levels.indexOfFirst { it.id == id }
    fun isLevelUnlocked(level: LevelDef?): Boolean {
        if (level == null || !level.builtIn) return true
        val idx = builtInIndex(level.id)
        return idx >= 0 && idx < profile.unlockedCount
    }

    fun markCompleted(level: LevelDef, timeSeconds: Double) {
        if (!level.builtIn) return
        profile.completed.add(level.id)
        val old = profile.bestTimes[level.id]
        if (old == null || timeSeconds < old) profile.bestTimes[level.id] = timeSeconds
        val oldRun = profile.longestStableTimes[level.id] ?: 0.0
        if (oldRun < level.stableSeconds) profile.longestStableTimes[level.id] = level.stableSeconds
        val idx = builtInIndex(level.id)
        if (idx >= 0) {
            val next = (idx + 2).coerceAtMost(BuiltinLevels.levels.size)
            if (next > profile.unlockedCount) profile.unlockedCount = next
        }
        saveProfile()
    }

    /** Records the longest continuous stable run; does not touch completion, unlock, or best times. */
    fun recordLongestStable(levelId: String, seconds: Double, persist: Boolean = true) {
        if (seconds <= 0.0) return
        val old = profile.longestStableTimes[levelId] ?: 0.0
        if (seconds > old) {
            profile.longestStableTimes[levelId] = seconds
            if (persist) saveProfile()
        }
    }

    /** A loaded save keeps growing its own best time while its run is continued. */
    fun recordLoadedEndlessLongest(levelId: String, saveId: String, seconds: Double) {
        if (seconds <= 0.0) return
        var changed = false
        val oldRecord = profile.longestStableTimes[levelId] ?: 0.0
        if (seconds > oldRecord) {
            profile.longestStableTimes[levelId] = seconds
            changed = true
        }
        val saves = profile.endlessSaves[levelId]
        val index = saves?.indexOfFirst { it.id == saveId } ?: -1
        if (saves != null && index >= 0) {
            val save = saves[index]
            if (seconds > save.longestStableSeconds) {
                saves[index] = save.copy(longestStableSeconds = seconds)
                saves.sortWith(ENDLESS_SAVE_ORDER)
                changed = true
            }
        }
        if (changed) saveProfile()
    }

    /** Saves are ordered by longest continuous stable run, with total time and recency as tie-breakers. */
    fun endlessSavesFor(levelId: String): List<EndlessSave> =
        profile.endlessSaves[levelId]?.sortedWith(ENDLESS_SAVE_ORDER) ?: emptyList()

    /**
     * Adds an endless snapshot. Up to [MAX_ENDLESS_SAVES] are kept; the longest-running save
     * is protected and the oldest other save is dropped when full.
     */
    fun saveEndlessRun(level: LevelDef, save: EndlessSave): Boolean {
        if (!level.builtIn || level.id != save.levelId) return false
        val list = profile.endlessSaves.getOrPut(level.id) { mutableListOf() }
        list.add(save)
        list.sortWith(ENDLESS_SAVE_ORDER)
        while (list.size > MAX_ENDLESS_SAVES) {
            val removeIndex = (1 until list.size).minByOrNull { list[it].savedAt } ?: break
            list.removeAt(removeIndex)
        }
        val oldLongest = profile.longestStableTimes[level.id] ?: 0.0
        if (save.longestStableSeconds > oldLongest) {
            profile.longestStableTimes[level.id] = save.longestStableSeconds
        }
        saveProfile()
        return true
    }

    fun deleteEndlessSave(levelId: String, saveId: String): Boolean {
        val list = profile.endlessSaves[levelId] ?: return false
        if (!list.removeAll { it.id == saveId }) return false
        if (list.isEmpty()) profile.endlessSaves.remove(levelId)
        saveProfile()
        return true
    }

    fun unlockAllLevels() {
        profile.unlockedCount = BuiltinLevels.levels.size
        saveProfile()
    }

    fun resetProgress() {
        backupData(i18n("重置冒险进度前自动备份"))
        profile.completed.clear()
        profile.bestTimes.clear()
        profile.longestStableTimes.clear()
        profile.endlessSaves.clear()
        profile.unlockedCount = 1
        saveProfile()
    }

    fun newCustomLevel(): LevelDef = BuiltinLevels.newBlank().also { it.id = newId("level") }
    fun newScenario(): ScenarioDef = ScenarioDef(
        id = newId("scene"), name = i18n("未命名场景"),
        starStarGravity = devConfig.starStarGravityDefault,
        stars = mutableListOf(
            com.shuangxingguidao.game.core.StarDef(1, -180.0, 0.0, 30.0),
            com.shuangxingguidao.game.core.StarDef(2, 180.0, 0.0, 22.0),
        ),
        planets = mutableListOf(
            com.shuangxingguidao.game.core.PlanetDef(1, 0.0, -220.0, 6.0, 0.0, 90.0),
        ),
    )

    fun saveCustomLevel(level: LevelDef): List<String> {
        val errs = Validation.validateLevel(level, devConfig.maxStars, devConfig.maxPlanetsPerLevel)
        if (errs.isNotEmpty()) return errs
        val idx = customLevels.indexOfFirst { it.id == level.id }
        if (idx >= 0) customLevels[idx] = level.deepCopy() else customLevels.add(level.deepCopy())
        saveCustomLevels()
        return emptyList()
    }

    fun deleteCustomLevel(id: String) {
        if (customLevels.none { it.id == id }) return
        backupData(i18n("删除自定义关卡前自动备份"))
        customLevels.removeAll { it.id == id }
        saveCustomLevels()
    }

    fun saveScenario(scenario: ScenarioDef): List<String> {
        val errs = Validation.validateScenario(scenario, devConfig.maxCreatorBodies)
        if (errs.isNotEmpty()) return errs
        val idx = scenarios.indexOfFirst { it.id == scenario.id }
        if (idx >= 0) scenarios[idx] = scenario.deepCopy() else scenarios.add(scenario.deepCopy())
        saveScenarios()
        return emptyList()
    }

    fun deleteScenario(id: String) {
        if (scenarios.none { it.id == id }) return
        backupData(i18n("删除创造场景前自动备份"))
        scenarios.removeAll { it.id == id }
        saveScenarios()
    }

    fun importLevelCode(code: String): Result<LevelDef> = runCatching {
        val level = ShareCodec.decodeLevel(code)
        level.builtIn = false
        if (customLevels.any { it.id == level.id } || BuiltinLevels.levels.any { it.id == level.id }) {
            level.id = newId("level")
        }
        val errs = Validation.validateLevel(level, devConfig.maxStars, devConfig.maxPlanetsPerLevel)
        if (errs.isNotEmpty()) throw IllegalArgumentException(errs.joinToString("；"))
        customLevels.add(level)
        saveCustomLevels()
        level
    }

    fun importScenarioCode(code: String): Result<ScenarioDef> = runCatching {
        val sc = ShareCodec.decodeScenario(code)
        if (scenarios.any { it.id == sc.id }) sc.id = newId("scene")
        val errs = Validation.validateScenario(sc, devConfig.maxCreatorBodies)
        if (errs.isNotEmpty()) throw IllegalArgumentException(errs.joinToString("；"))
        scenarios.add(sc)
        saveScenarios()
        sc
    }

    // --- backups / rollback ---
    fun listBackups(): List<BackupInfo> {
        backupDir.mkdirs()
        return backupDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.mapNotNull { f ->
                try {
                    val o = JSONObject(f.readText())
                    BackupInfo(
                        kind = o.optString("type", "config"),
                        timestamp = o.optLong("createdAt", f.lastModified()),
                        reason = o.optString("reason", ""),
                        file = f,
                    )
                } catch (e: Exception) { null }
            }?.sortedByDescending { it.timestamp } ?: emptyList()
    }

    fun backupConfig(reason: String): BackupInfo {
        return writeBackup("config", "cfg", reason) {
            JSONObject()
                .put("type", "config").put("createdAt", System.currentTimeMillis()).put("reason", reason)
                .put("devConfig", devConfig.toJson())
        }
    }

    fun backupData(reason: String): BackupInfo {
        return writeBackup("data", "data", reason) {
            JSONObject()
                .put("type", "data").put("createdAt", System.currentTimeMillis()).put("reason", reason)
                .put("profile", profile.toJson()).put("devConfig", devConfig.toJson())
                .put("customLevels", JSONArray().apply { customLevels.forEach { put(it.toJson()) } })
                .put("scenarios", JSONArray().apply { scenarios.forEach { put(it.toJson()) } })
                .put(
                    "textures",
                    JSONObject()
                        .put("star", textures.encodeBase64(OrbitTextureKind.STAR) ?: JSONObject.NULL)
                        .put("planet", textures.encodeBase64(OrbitTextureKind.PLANET) ?: JSONObject.NULL),
                )
        }
    }

    private fun writeBackup(kind: String, prefix: String, reason: String, build: () -> JSONObject): BackupInfo {
        backupDir.mkdirs()
        val now = System.currentTimeMillis()
        val file = File(backupDir, "${prefix}_${now}.json")
        val obj = build()
        writeAtomic(file, obj.toString())
        pruneBackups(prefix, if (prefix == "cfg") 20 else 20)
        return BackupInfo(kind, now, reason, file)
    }

    private fun pruneBackups(prefix: String, keep: Int) {
        val files = backupDir.listFiles { f -> f.isFile && f.name.startsWith(prefix + "_") && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() } ?: return
        files.drop(keep).forEach { it.delete() }
    }

    fun restoreBackup(info: BackupInfo): Result<Unit> = runCatching {
        val o = JSONObject(info.file.readText())
        when (info.kind) {
            "config" -> {
                val cfg = DevConfig.fromJson(o.getJSONObject("devConfig"))
                val errs = Validation.validateDevConfig(cfg)
                if (errs.isNotEmpty()) throw IllegalArgumentException(errs.joinToString("；"))
                applyDevConfig(cfg, i18n("恢复配置备份"))
                Unit
            }
            "data" -> {
                backupData(i18n("恢复数据备份前自动备份"))
                val p = Profile.fromJson(o.optJSONObject("profile"))
                val dcObj = o.optJSONObject("devConfig")
                val dc = if (dcObj != null) DevConfig.fromJson(dcObj) else devConfig
                if (Validation.validateDevConfig(dc).isNotEmpty()) throw IllegalArgumentException(i18n("备份中的开发配置无效"))
                val levels = mutableListOf<LevelDef>()
                o.optJSONArray("customLevels")?.let { arr ->
                    for (i in 0 until arr.length()) levels.add(LevelDef.fromJson(arr.getJSONObject(i)))
                }
                val scs = mutableListOf<ScenarioDef>()
                o.optJSONArray("scenarios")?.let { arr ->
                    for (i in 0 until arr.length()) scs.add(ScenarioDef.fromJson(arr.getJSONObject(i)))
                }
                val texObj = o.optJSONObject("textures")
                val starTex = texObj?.optString("star")?.takeIf { it.isNotBlank() && it != "null" }
                val planetTex = texObj?.optString("planet")?.takeIf { it.isNotBlank() && it != "null" }
                if (starTex != null) textures.restoreFromBase64(OrbitTextureKind.STAR, starTex).getOrThrow()
                else textures.clear(OrbitTextureKind.STAR)
                if (planetTex != null) textures.restoreFromBase64(OrbitTextureKind.PLANET, planetTex).getOrThrow()
                else textures.clear(OrbitTextureKind.PLANET)
                profile = p
                devConfig = dc
                customLevels.clear(); customLevels.addAll(levels)
                scenarios.clear(); scenarios.addAll(scs)
                saveProfile(); saveDevConfig(); saveCustomLevels(); saveScenarios()
            }
            else -> throw IllegalArgumentException(i18n("未知备份类型"))
        }
    }

    fun applyDevConfig(newConfig: DevConfig, reason: String = i18n("应用开发参数")): List<String> {
        val errs = Validation.validateDevConfig(newConfig)
        if (errs.isNotEmpty()) return errs
        backupConfig(i18n("%s（自动备份）", "%s (auto backup)", reason))
        writeAtomic(lastGoodFile, devConfig.toJson().toString())
        devConfig = newConfig
        saveDevConfig()
        bootMarker.writeText(System.currentTimeMillis().toString())
        pendingConfigConfirm = true
        configEpoch++
        revision++
        return emptyList()
    }

    fun updateDevConfig(newConfig: DevConfig): List<String> {
        val errs = Validation.validateDevConfig(newConfig)
        if (errs.isNotEmpty()) return errs
        devConfig = newConfig
        saveDevConfig()
        return emptyList()
    }

    fun confirmSoon() {
        if (!pendingConfigConfirm) return
        Handler(Looper.getMainLooper()).postDelayed({ confirmDevConfig() }, 1800)
    }

    fun confirmDevConfig() {
        if (bootMarker.exists()) bootMarker.delete()
        pendingConfigConfirm = false
    }

    fun restoreDefaultDevConfig(): List<String> = applyDevConfig(DevConfig(), i18n("恢复默认开发参数"))

}
