package com.loggym.domain.rest

/** Reproduz um aviso sonoro curto ao término natural do descanso. */
interface RestSoundPlayer {
    fun playRestComplete()
    /** S16: sinal curto de comemoração ao concluir a última série do treino. */
    fun playWorkoutComplete() = playRestComplete()
}

object NoOpRestSoundPlayer : RestSoundPlayer {
    override fun playRestComplete() = Unit
}
