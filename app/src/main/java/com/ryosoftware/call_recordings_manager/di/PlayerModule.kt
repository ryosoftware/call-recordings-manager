package com.ryosoftware.call_recordings_manager.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import com.ryosoftware.call_recordings_manager.player.AudioPlayer
import com.ryosoftware.call_recordings_manager.player.Media3AudioPlayer

/**
 * Not scoped: each ViewModel that needs a player gets its own and releases it in onCleared, so
 * the player lives exactly as long as the screen (and survives configuration changes).
 */
@Module
@InstallIn(ViewModelComponent::class)
abstract class PlayerModule {

    @Binds
    abstract fun bindAudioPlayer(impl: Media3AudioPlayer): AudioPlayer
}
