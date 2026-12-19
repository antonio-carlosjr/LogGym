package com.loggym.domain.model

/**
 * S16: cor da divisão gravada como índice de uma paleta fixa (a cor concreta fica no tema, que pode evoluir).
 * Nulo = automática, estável pelo id da divisão de origem (ou pelo nome, no histórico sem divisão).
 */
object WorkoutColors {
    const val COUNT = 8

    fun resolve(color: Int?, stableKey: Long): Int = color?.takeIf { it in 0 until COUNT }
        ?: Math.floorMod(stableKey * 2_654_435_761L, COUNT.toLong()).toInt()

    fun resolve(color: Int?, name: String): Int = resolve(color, name.trim().lowercase().hashCode().toLong())
}
