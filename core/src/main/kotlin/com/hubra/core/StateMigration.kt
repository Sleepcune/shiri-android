package com.hubra.core

import java.time.Instant

object StateMigration {
    const val CURRENT = 3
    /** In-memory migration only; the repository commits the returned state atomically. */
    fun toV2(state: AppState, now: Instant): AppState {
        if (state.schemaVersion == CURRENT) return state
        require(state.schemaVersion in 1..2) { "不支持的数据版本：${state.schemaVersion}" }
        val normalized=CoreFunctions.normalizeSemesters(state)
        val messages=run {
            var previousUser: String?=null
            normalized.messages.map { message ->
                if(message.role=="user")previousUser=message.id
                if(message.role=="assistant" && message.requestId==null)message.copy(requestId=previousUser) else message
            }
        }
        val attached=normalized.copy(messages=messages)
        val attachments=attached.attachments.map { image ->
            val linkedMessages=messages.filter{image.id in it.attachmentIds}
            val linkedMeals=attached.meals.filter{!it.deleted && image.id in it.attachmentIds}
            val importTime=image.importedAt.takeIf{validInstant(it)} ?: linkedMessages.mapNotNull{m->m.createdAt.takeIf{validInstant(it)}}.minOrNull() ?: now.toString()
            val date=image.date ?: linkedMeals.map{it.date}.distinct().singleOrNull()
            image.copy(purposes=AttachmentPolicy.classifications(attached,image),importedAt=importTime,date=date)
        }
        return attached.copy(schemaVersion=2,attachments=attachments)
    }
    /** Migrate legacy v1/v2 snapshots (including backup snapshots) to the current schema. */
    fun toV3(state: AppState, now: Instant): AppState {
        val base = when (state.schemaVersion) {
            1, 2 -> toV2(state, now)
            CURRENT -> state
            else -> throw IllegalArgumentException("不支持的数据版本：${state.schemaVersion}")
        }
        val legacyDefault = base.profiles.firstOrNull { profile ->
            profile.id == "monk" && profile.name == "Monk" && profile.baseUrl == "https://monk.party/v1" &&
                profile.textModel == "monk" && profile.imageModel == "monk"
        }
        val profiles = base.profiles.map { profile ->
            if (profile.id == legacyDefault?.id) profile.copy(
                name = "自定义 API",
                baseUrl = "",
                textModel = "",
                imageModel = "",
                textModels = emptyList(),
                imageModels = emptyList(),
                supportsImages = false,
                supportsTools = false,
                supportsJson = false,
                testedAt = null
            ) else profile
        }
        val settings = base.settings.copy(
            activeProfileId = base.settings.activeProfileId,
            imageProfileId = base.settings.imageProfileId,
            reportProfileId = base.settings.reportProfileId,
            aiContextMessageCount = base.settings.aiContextMessageCount.coerceIn(1, 20)
        )
        val deferrals = base.taskDeferrals.mapNotNull { item ->
            runCatching { java.time.LocalDate.parse(item.sourceDate); java.time.LocalDate.parse(item.targetDate); item }
                .getOrNull()
        }
        val reports = base.reports.map { report ->
            if (report.summary.isNotBlank() || report.content.isBlank()) report
            else report.copy(summary = report.content.lineSequence().filter { it.isNotBlank() }.take(3).joinToString("\n").take(150))
        }
        return base.copy(schemaVersion = CURRENT, settings = settings, profiles = profiles, taskDeferrals = deferrals, reports = reports)
    }
    fun migrate(state: AppState, now: Instant): AppState = toV3(state, now)
    private fun validInstant(value:String)=runCatching{Instant.parse(value)}.isSuccess
}
