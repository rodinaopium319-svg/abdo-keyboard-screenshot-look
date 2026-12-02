package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

data class ShortcutSnapshot(
    val exactMap: Map<String, ShortcutEntity> = emptyMap(),
    val lowerCaseMap: Map<String, ShortcutEntity> = emptyMap(),
    val maxTriggerLength: Int = 0
) {
    companion object {
        val EMPTY = ShortcutSnapshot()

        fun fromEntities(entities: List<ShortcutEntity>): ShortcutSnapshot {
            if (entities.isEmpty()) return EMPTY
            val exact = HashMap<String, ShortcutEntity>(entities.size * 2)
            val lower = HashMap<String, ShortcutEntity>(entities.size * 2)
            var maxLen = 0
            for (entity in entities) {
                if (!entity.isEnabled || entity.trigger.isEmpty()) continue
                exact[entity.trigger] = entity
                lower.putIfAbsent(entity.trigger.lowercase(), entity)
                if (entity.trigger.length > maxLen) {
                    maxLen = entity.trigger.length
                }
            }
            return ShortcutSnapshot(
                exactMap = exact,
                lowerCaseMap = lower,
                maxTriggerLength = maxLen
            )
        }
    }
}

class ShortcutRepository(private val dao: ShortcutDao) {

    @Volatile
    var snapshot: ShortcutSnapshot = ShortcutSnapshot.EMPTY
        private set

    val allShortcutsFlow: Flow<List<ShortcutEntity>> = dao.observeAll().onEach { list ->
        snapshot = ShortcutSnapshot.fromEntities(list)
    }

    suspend fun refreshSnapshot() {
        val enabled = dao.getAllEnabledOnce()
        snapshot = ShortcutSnapshot.fromEntities(enabled)
    }

    suspend fun upsertShortcut(
        id: Long? = null,
        trigger: String,
        replacement: String,
        isEnabled: Boolean = true
    ) {
        val cleanTrigger = trigger.trim()
        require(cleanTrigger.isNotEmpty()) { "Trigger cannot be empty" }
        require(!cleanTrigger.any(Char::isWhitespace)) { "Trigger cannot contain spaces" }
        require(replacement.isNotEmpty()) { "Replacement cannot be empty" }

        val now = System.currentTimeMillis()
        val existingByTrigger = dao.findByTrigger(cleanTrigger)
        val entity = if (id != null && id > 0L) {
            ShortcutEntity(
                id = id,
                trigger = cleanTrigger,
                replacement = replacement,
                isEnabled = isEnabled,
                createdAt = existingByTrigger?.createdAt ?: now,
                updatedAt = now
            )
        } else if (existingByTrigger != null) {
            existingByTrigger.copy(
                replacement = replacement,
                isEnabled = isEnabled,
                updatedAt = now
            )
        } else {
            ShortcutEntity(
                trigger = cleanTrigger,
                replacement = replacement,
                isEnabled = isEnabled,
                createdAt = now,
                updatedAt = now
            )
        }
        dao.insertOrReplace(entity)
        refreshSnapshot()
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        dao.setEnabled(id, enabled)
        refreshSnapshot()
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
        refreshSnapshot()
    }

    suspend fun exportJson(): String {
        return ShortcutJsonCodec.exportToJson(dao.getAllOnce())
    }

    suspend fun importJson(rawJson: String, replaceExisting: Boolean): Result<Int> {
        val parsed = ShortcutJsonCodec.importFromJson(rawJson)
        return parsed.map { items ->
            if (replaceExisting) {
                dao.deleteAll()
            }
            val now = System.currentTimeMillis()
            val entities = items.map { item ->
                val existing = if (!replaceExisting) dao.findByTrigger(item.trigger) else null
                ShortcutEntity(
                    id = existing?.id ?: 0L,
                    trigger = item.trigger,
                    replacement = item.replacement,
                    isEnabled = item.isEnabled,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now
                )
            }
            if (entities.isNotEmpty()) {
                dao.insertOrReplaceAll(entities)
            }
            refreshSnapshot()
            entities.size
        }
    }
}
