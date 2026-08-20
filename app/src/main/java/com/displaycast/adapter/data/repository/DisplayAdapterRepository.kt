package com.displaycast.adapter.data.repository

import android.content.Intent
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import kotlinx.coroutines.flow.Flow

/**
 * Source of truth for external screens this phone can cast to, wired or wireless.
 *
 * Pairing a *new* wireless (Miracast) display has no public app-facing API on Android -- the user
 * pairs it once from system Cast settings, exactly like a Bluetooth device. Once paired (or once a
 * wired adapter is plugged in), it surfaces here identically as a [DisplayAdapterDevice].
 */
interface DisplayAdapterRepository {

    /** Currently reachable displays, wired and wireless, updated live as they connect/disconnect. */
    fun observeDevices(): Flow<List<DisplayAdapterDevice>>

    /** Looks up a previously-observed device by id, e.g. to resume/validate a mirroring target. */
    fun findDevice(displayId: Int): DisplayAdapterDevice?

    /** Intent that opens the system screen for pairing a new wireless (Miracast) display. */
    fun wirelessPairingSettingsIntent(): Intent
}
