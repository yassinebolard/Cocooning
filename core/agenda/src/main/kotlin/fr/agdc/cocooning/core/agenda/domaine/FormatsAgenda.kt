package fr.agdc.cocooning.core.agenda.domaine

import java.time.LocalTime

/** Écritures des heures à la française, partagées par les écrans et les rappels. */
object FormatsAgenda {
    /** « 14 h », « 9 h 05 ». */
    fun heure(heure: LocalTime): String =
        if (heure.minute == 0) "${heure.hour} h" else "${heure.hour} h ${heure.minute.toString().padStart(2, '0')}"
}
