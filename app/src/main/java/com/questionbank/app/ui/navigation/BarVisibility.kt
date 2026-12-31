package com.questionbank.app.ui.navigation

/** P2: only the question lists have the hide icon, so only they may lose the bottom bar (no screen can trap the user). */
fun hidesBottomBar(route: String?, barsHidden: Boolean): Boolean =
    barsHidden && (route == Routes.QUESTIONS || route == Routes.CHAPTER_CQ_QUESTIONS)
