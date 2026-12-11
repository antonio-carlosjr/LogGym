package com.loggym.domain.rest

/** Reproduz um aviso sonoro curto ao término natural do descanso. */
interface RestSoundPlayer {
    fun playRestComplete()
}

object NoOpRestSoundPlayer : RestSoundPlayer {
    override fun playRestComplete() = Unit
}
