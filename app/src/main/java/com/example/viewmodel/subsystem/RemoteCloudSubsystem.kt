package com.example.viewmodel.subsystem

import android.content.Context
import com.example.data.remote.RemoteConnectionsRepository
import com.example.data.remote.RemoteProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface IRemoteCloudSubsystem {
    suspend fun listProfiles(): List<RemoteProfile>
}

class RemoteCloudSubsystem(
    private val context: Context
) : IRemoteCloudSubsystem {
    private val connectionsRepo = RemoteConnectionsRepository(context)

    override suspend fun listProfiles(): List<RemoteProfile> = withContext(Dispatchers.IO) {
        connectionsRepo.loadProfiles()
    }
}
