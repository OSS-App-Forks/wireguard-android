/*
 * Copyright © 2017-2025 WireGuard LLC. All Rights Reserved.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.wireguard.android.model

import com.wireguard.android.databinding.Keyed
import java.io.File

class KeyedFile(val file: File, private val forcedKey: String? = null) : Keyed<String> {
    override val key: String
        get() = forcedKey ?: if (file.isDirectory) "${file.name}/" else file.name
}
