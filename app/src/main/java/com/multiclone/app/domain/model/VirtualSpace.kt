package com.multiclone.app.domain.model

import java.util.UUID

object VirtualSpace {
    const val TEMPLATE = "com.multiclone.space"
    private const val PREFIX = "com.multiclone.instance.v"
    private val pattern = Regex(Regex.escape(PREFIX) + "[0-9a-f]{32}")

    fun newPackage() = PREFIX + UUID.randomUUID().toString().replace("-", "")
    fun isInstance(packageName: String) = pattern.matches(packageName)
}
