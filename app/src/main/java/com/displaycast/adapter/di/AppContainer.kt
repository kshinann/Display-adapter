package com.displaycast.adapter.di

import android.content.Context
import com.displaycast.adapter.data.display.DisplayAdapterDataSource
import com.displaycast.adapter.data.repository.DisplayAdapterRepository
import com.displaycast.adapter.data.repository.DisplayAdapterRepositoryImpl
import com.displaycast.adapter.mirror.MirrorSessionBus

/** Small hand-rolled DI container (no Hilt/Dagger dependency for an app this size). */
class AppContainer(context: Context) {

    val displayAdapterRepository: DisplayAdapterRepository =
        DisplayAdapterRepositoryImpl(DisplayAdapterDataSource(context))

    /** Live state of the current mirroring session, owned by [com.displaycast.adapter.mirror.ScreenMirrorService]. */
    val mirrorSessionState = MirrorSessionBus.state
}

fun Context.appContainer(): AppContainer =
    (applicationContext as com.displaycast.adapter.DisplayCastApplication).container
