package com.pixelfox.agenda.utils;

import android.content.Context;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import java.text.SimpleDateFormat;
import java.util.Locale;

public class LocaleHelper {

    /**
     * Obtiene el Locale que la aplicación está utilizando actualmente.
     */
    public static Locale getAppLocale(Context context) {
        LocaleListCompat currentLocales = AppCompatDelegate.getApplicationLocales();
        
        if (!currentLocales.isEmpty()) {
            return currentLocales.get(0);
        }

        Locale systemLocale = Locale.getDefault();
        if (systemLocale.getLanguage().equals("es")) {
            return systemLocale;
        }

        return Locale.ENGLISH;
    }

    /**
     * Crea un SimpleDateFormat con el Locale de la aplicación.
     */
    public static SimpleDateFormat getSimpleDateFormat(Context context, String pattern) {
        return new SimpleDateFormat(pattern, getAppLocale(context));
    }
}
