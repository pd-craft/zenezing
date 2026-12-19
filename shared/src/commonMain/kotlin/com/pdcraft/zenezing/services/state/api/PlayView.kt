package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.settings.Settings

/** The Play screen's view: Stage (the stage slot), Quick (the effect chips), Pro (the full list). Never saved. */
enum class PlayView { Stage, Quick, Pro }

/** Whether the Settings switches let [view] show: Stage always, Quick with Show Quick, Pro with Show Pro. */
fun PlayView.isShownBy(settings: Settings): Boolean =
    when (this) {
        PlayView.Stage -> true
        PlayView.Quick -> settings.showFxTabs
        PlayView.Pro -> settings.showPro
    }
