package com.splashcontroll.v2.data

internal fun shouldSyncTeamShare(enabled: Boolean, sharedAthleteId: String?, changedAthleteIds: Set<String>?): Boolean =
    enabled && (changedAthleteIds == null || changedAthleteIds.isNotEmpty() && (sharedAthleteId == null || sharedAthleteId in changedAthleteIds))

internal fun shouldSyncGroupShare(enabled: Boolean, members: Set<String>, changedAthleteIds: Set<String>?): Boolean =
    enabled && (changedAthleteIds == null || changedAthleteIds.any { it in members })

