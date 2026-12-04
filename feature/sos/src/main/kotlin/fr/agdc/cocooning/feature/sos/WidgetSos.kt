package fr.agdc.cocooning.feature.sos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/**
 * Widget S.O.S de l'écran d'accueil (EF-SOS-01). Comme la tuile, un toucher ouvre seulement l'écran
 * du bouton à maintenir ([RaccourciSosActivity]) : il n'envoie jamais l'alerte lui-même.
 */
class WidgetSos : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val ouvrir = PendingIntent.getActivity(
            context,
            0,
            RaccourciSosActivity.intention(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val vue = RemoteViews(context.packageName, R.layout.widget_sos).apply {
            setOnClickPendingIntent(R.id.widget_sos, ouvrir)
        }
        ids.forEach { manager.updateAppWidget(it, vue) }
    }
}
