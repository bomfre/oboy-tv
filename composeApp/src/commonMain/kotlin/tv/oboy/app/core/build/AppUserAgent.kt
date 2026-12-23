package tv.oboy.app.core.build

import tv.oboy.app.core.network.NetworkSettings

internal val appUserAgent: String
    get() = NetworkSettings.userAgent.value.ifBlank { "OboyTV/${AppVersionConfig.VERSION_NAME.ifBlank { "dev" }}" }
