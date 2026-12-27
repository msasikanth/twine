// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import kotlinx.coroutines.flow.StateFlow

data class VaultStatus(
  val active: Boolean = false,
  val busy: Boolean = false,
  val message: String = "",
  val lastSuccess: Long = 0,
)

internal interface VaultBackend {
  val state: StateFlow<VaultStatus>

  fun generate(): String

  suspend fun refresh(): Boolean

  suspend fun isActive(): Boolean

  suspend fun connect(url: String, user: String, password: String, code: String, create: Boolean)

  suspend fun sync(manual: Boolean): Boolean

  suspend fun disconnect()

  suspend fun prepareForLocalReset(): Boolean
}
