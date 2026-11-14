package com.example.batterystorage.practice4.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Імітаційне джерело даних про станції накопичення енергії.
 * Повертає ХОЛОДНИЙ Flow: код усередині flow { } виконується заново
 * для кожного нового колектора.
 */
object StationRepository {

    private val now = System.currentTimeMillis()
    private const val HOUR = 3_600_000L

    private val stations = listOf(
        BatteryStation(1, "Білоцерківська BESS", "Літій-іонна",
            "Станція для згладжування пікового навантаження міської мережі.",
            49.8096, 30.1121, 5000, 78, StationStatus.CHARGING, now - 1 * HOUR),
        BatteryStation(2, "Київ-Північ Storage", "Літій-іонна",
            "Резервне живлення підстанції північного району.",
            50.5100, 30.4900, 8000, 54, StationStatus.DISCHARGING, now - 3 * HOUR),
        BatteryStation(3, "Бровари Grid Battery", "Літій-іонна",
            "Регулювання частоти в енергосистемі.",
            50.5110, 30.7900, 3500, 92, StationStatus.IDLE, now - 26 * HOUR),
        BatteryStation(4, "Ірпінь Backup", "Свинцево-кислотна",
            "Аварійне електропостачання житлового кварталу.",
            50.5218, 30.2506, 1200, 35, StationStatus.CHARGING, now - 5 * HOUR),
        BatteryStation(5, "Васильків Flow", "Проточна",
            "Ванадієва проточна батарея для тривалого зберігання.",
            50.1800, 30.3200, 2500, 61, StationStatus.DISCHARGING, now - 8 * HOUR),
        BatteryStation(6, "Бориспіль Hub", "Літій-іонна",
            "Накопичувач поряд із сонячною електростанцією.",
            50.3520, 30.9550, 6000, 18, StationStatus.MAINTENANCE, now - 72 * HOUR),
        BatteryStation(7, "Фастів Lead-Acid", "Свинцево-кислотна",
            "Недорогий накопичувач для промислової зони.",
            50.0780, 29.9170, 900, 47, StationStatus.IDLE, now - 12 * HOUR),
        BatteryStation(8, "Обухів Supercap", "Суперконденсатор",
            "Миттєва компенсація короткочасних просідань напруги.",
            50.1070, 30.6210, 1500, 99, StationStatus.IDLE, now - 2 * HOUR)
    )

    /** Імітація завантаження: невелика затримка, потім один список. */
    fun stations(): Flow<List<BatteryStation>> = flow {
        delay(800)
        emit(stations)
    }

    fun byId(id: Int): BatteryStation? = stations.firstOrNull { it.id == id }
}
