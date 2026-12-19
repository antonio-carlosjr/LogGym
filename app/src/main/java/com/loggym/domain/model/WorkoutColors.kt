package com.loggym.domain.model

/**
 * S16: cor da divisão gravada como índice de uma paleta fixa (a cor concreta fica no tema, que pode evoluir).
 * Nulo = automática, estável pelo id da divisão de origem (ou pelo nome, no histórico sem divisão).
 */
object WorkoutColors {
    const val COUNT = 16

    fun resolve(color: Int?, stableKey: Long): Int = color?.takeIf { it in 0 until COUNT }
        ?: Math.floorMod(stableKey * 2_654_435_761L, COUNT.toLong()).toInt()

    fun resolve(color: Int?, name: String): Int = resolve(color, name.trim().lowercase().hashCode().toLong())

    /**
     * 0.6.1: automática pela posição da divisão no plano (1ª, 2ª, 3ª… recebem cores diferentes, sem repetir até
     * [COUNT]); o nome só é usado quando a divisão de origem não existe mais.
     */
    fun resolve(color: Int?, position: Int?, name: String): Int = color?.takeIf { it in 0 until COUNT }
        ?: position?.let { Math.floorMod(it, COUNT) } ?: resolve(null, name)
}
