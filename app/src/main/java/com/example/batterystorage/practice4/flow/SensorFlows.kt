package com.example.batterystorage.practice4.flow

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.IOException
import kotlin.random.Random

/**
 * Імітація датчиків системи накопичення енергії.
 * Усі функції повертають ХОЛОДНІ потоки: значення генеруються
 * лише тоді, коли хтось збирає (collect) потік.
 */
object SensorFlows {

    /** Датчик рівня заряду (%), нове значення щосекунди. */
    fun chargeLevelFlow(): Flow<Int> = flow {
        var level = 50
        while (true) {
            delay(1000)
            level = (level + Random.nextInt(-5, 6)).coerceIn(0, 100)
            emit(level)
        }
    }

    /**
     * Нестабільний швидкий датчик (кожні 200 мс): іноді видає помилкові
     * значення (>100), а після 50 вимірів кидає виняток — для демонстрації
     * filter / sample / catch.
     */
    fun unstableChargeFlow(): Flow<Int> = flow {
        var level = 60
        var count = 0
        while (true) {
            delay(200)
            count++
            if (count > 50) throw IOException("Датчик перестав відповідати")
            level = (level + Random.nextInt(-3, 4)).coerceIn(0, 100)
            // ~10% вимірювань — "шум" з некоректним значенням
            emit(if (Random.nextInt(10) == 0) 255 else level)
        }
    }

    /** Датчик температури (°C), кожні 1,5 с; кожне 7-ме вимірювання — збій. */
    fun temperatureFlow(): Flow<Double> = flow {
        var n = 0
        while (true) {
            delay(1500)
            n++
            if (n % 7 == 0) throw IOException("Збій датчика температури")
            emit(20 + Random.nextDouble() * 25)
        }
    }
}
