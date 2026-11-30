package com.pixelfox.agenda.utils;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import com.pixelfox.agenda.ClassItem;
import com.pixelfox.agenda.R;
import com.pixelfox.agenda.StorageHelper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ScheduleExportHelper {

    private static final String TAG = "ScheduleExportHelper";

    private static class RenderSession {
        String subject;
        String colorHex;
        String classroom;
        String building;
        String teacher;
        String startTime;
        String endTime;
        int dayIndex; // 0=Lunes, ..., 6=Domingo
    }

    public static void exportScheduleAsImage(Context context, List<ClassItem> classList) {
        if (classList == null || classList.isEmpty()) {
            Toast.makeText(context, R.string.error_no_schedule_to_share, Toast.LENGTH_SHORT).show();
            return;
        }

        // 1. Extraer y agrupar sesiones por día
        List<RenderSession> allSessions = new ArrayList<>();
        for (ClassItem item : classList) {
            if (item.getSchedules() != null && !item.getSchedules().isEmpty()) {
                for (ClassItem.ScheduleSession s : item.getSchedules()) {
                    int dayIdx = StorageHelper.getDayIndexRobust(s.getDay());
                    if (dayIdx >= 0 && dayIdx < 7) {
                        RenderSession rs = new RenderSession();
                        rs.subject = item.getSubject() != null ? item.getSubject() : "";
                        rs.colorHex = item.getColor() != null ? item.getColor() : "#1A237E";
                        rs.classroom = s.getClassroom();
                        rs.building = item.getBuilding();
                        rs.teacher = item.getTeacher();
                        rs.startTime = s.getStartTime() != null ? s.getStartTime() : "";
                        rs.endTime = s.getEndTime() != null ? s.getEndTime() : "";
                        rs.dayIndex = dayIdx;
                        allSessions.add(rs);
                    }
                }
            }
        }

        if (allSessions.isEmpty()) {
            Toast.makeText(context, R.string.error_no_schedule_to_share, Toast.LENGTH_SHORT).show();
            return;
        }

        // Ordenar por día y hora de inicio
        Collections.sort(allSessions, (a, b) -> {
            if (a.dayIndex != b.dayIndex) {
                return Integer.compare(a.dayIndex, b.dayIndex);
            }
            return a.startTime.compareTo(b.startTime);
        });

        // 2. Agrupar por días
        @SuppressWarnings("unchecked")
        List<RenderSession>[] daySessions = new List[7];
        for (int i = 0; i < 7; i++) {
            daySessions[i] = new ArrayList<>();
        }
        for (RenderSession rs : allSessions) {
            daySessions[rs.dayIndex].add(rs);
        }

        // 3. Medir dimensiones necesarias para la imagen
        int width = 1080;
        int padding = 48;
        int currentY = 0;

        // Medir altura total
        currentY += 180; // Encabezado
        for (int i = 0; i < 7; i++) {
            if (!daySessions[i].isEmpty()) {
                currentY += 60; // Título del día
                for (RenderSession s : daySessions[i]) {
                    currentY += 130; // Tarjeta de clase + margen
                }
                currentY += 24; // Espaciado entre días
            }
        }
        currentY += 100; // Pie de página

        int height = Math.max(currentY, 600);

        // 4. Crear Bitmap y Canvas
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        // Fondo
        canvas.drawColor(Color.parseColor("#F8F9FA"));

        // Paints
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Paint headerTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerTitlePaint.setColor(Color.parseColor("#1F1F1F"));
        headerTitlePaint.setTextSize(48f);
        headerTitlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint headerSubtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerSubtitlePaint.setColor(Color.parseColor("#757575"));
        headerSubtitlePaint.setTextSize(26f);

        Paint dayTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dayTitlePaint.setColor(Color.parseColor("#1565C0"));
        dayTitlePaint.setTextSize(32f);
        dayTitlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint classTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        classTitlePaint.setColor(Color.parseColor("#212121"));
        classTitlePaint.setTextSize(30f);
        classTitlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint classSubtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        classSubtitlePaint.setColor(Color.parseColor("#616161"));
        classSubtitlePaint.setTextSize(24f);

        Paint cardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBgPaint.setColor(Color.WHITE);

        Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 5. Dibujar Encabezado
        int drawY = 80;

        // Franja decorativa superior
        bgPaint.setColor(Color.parseColor("#1565C0"));
        canvas.drawRect(0, 0, width, 16, bgPaint);

        canvas.drawText(context.getString(R.string.export_schedule_title), padding, drawY, headerTitlePaint);
        drawY += 40;

        SharedPreferences prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        String username = prefs.getString("username", null);
        String subTitleText = (username != null && !username.isEmpty())
                ? context.getString(R.string.export_schedule_subtitle_user, username)
                : context.getString(R.string.export_schedule_subtitle_default);
        canvas.drawText(subTitleText, padding, drawY, headerSubtitlePaint);
        drawY += 60;

        // Línea divisoria
        bgPaint.setColor(Color.parseColor("#E0E0E0"));
        canvas.drawLine(padding, drawY, width - padding, drawY, bgPaint);
        drawY += 40;

        // 6. Dibujar cada Día y sus Clases
        String[] daysOfWeek = context.getResources().getStringArray(R.array.days_of_week);

        for (int i = 0; i < 7; i++) {
            if (!daySessions[i].isEmpty()) {
                String dayName = (daysOfWeek != null && i < daysOfWeek.length) ? daysOfWeek[i] : "Día " + (i + 1);
                canvas.drawText(dayName.toUpperCase(), padding, drawY, dayTitlePaint);
                drawY += 32;

                for (RenderSession rs : daySessions[i]) {
                    int cardHeight = 110;
                    RectF cardRect = new RectF(padding, drawY, width - padding, drawY + cardHeight);

                    // Sombra / Tarjeta de fondo blanco
                    canvas.drawRoundRect(cardRect, 16f, 16f, cardBgPaint);

                    // Indicador lateral de color de la materia
                    try {
                        indicatorPaint.setColor(Color.parseColor(rs.colorHex));
                    } catch (Exception e) {
                        indicatorPaint.setColor(Color.parseColor("#1565C0"));
                    }
                    RectF indicatorRect = new RectF(padding, drawY, padding + 20, drawY + cardHeight);
                    canvas.drawRoundRect(indicatorRect, 16f, 16f, indicatorPaint);
                    // Tapar esquinas derechas del indicador para que quede recto contra la tarjeta
                    canvas.drawRect(padding + 10, drawY, padding + 20, drawY + cardHeight, indicatorPaint);

                    // Texto de la materia
                    float textX = padding + 40;
                    float textY = drawY + 45;
                    canvas.drawText(rs.subject, textX, textY, classTitlePaint);

                    // Detalles (Hora, Aula, Edificio)
                    StringBuilder details = new StringBuilder();
                    if (rs.startTime != null && !rs.startTime.isEmpty()) {
                        details.append(rs.startTime);
                        if (rs.endTime != null && !rs.endTime.isEmpty()) {
                            details.append(" - ").append(rs.endTime);
                        }
                    }
                    if (rs.classroom != null && !rs.classroom.isEmpty()) {
                        if (details.length() > 0) details.append(" • ");
                        details.append("Aula: ").append(rs.classroom);
                    }
                    if (rs.building != null && !rs.building.isEmpty()) {
                        if (details.length() > 0) details.append(" • ");
                        details.append("Edificio: ").append(rs.building);
                    }

                    canvas.drawText(details.toString(), textX, textY + 40, classSubtitlePaint);

                    drawY += cardHeight + 16;
                }
                drawY += 24;
            }
        }

        // 7. Pie de página
        drawY += 20;
        bgPaint.setColor(Color.parseColor("#E0E0E0"));
        canvas.drawLine(padding, drawY, width - padding, drawY, bgPaint);
        drawY += 40;

        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(Color.parseColor("#9E9E9E"));
        footerPaint.setTextSize(22f);
        canvas.drawText(context.getString(R.string.export_schedule_footer), padding, drawY, footerPaint);

        // 8. Guardar Imagen y Compartir
        try {
            File cachePath = new File(context.getCacheDir(), "schedules");
            if (!cachePath.exists()) cachePath.mkdirs();

            File imageFile = new File(cachePath, "horario_nest.png");
            FileOutputStream stream = new FileOutputStream(imageFile);
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            stream.flush();
            stream.close();

            Uri contentUri = FileProvider.getUriForFile(context, "com.pixelfox.agenda.fileprovider", imageFile);
            if (contentUri != null) {
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_schedule_image_chooser)));
            }
        } catch (IOException e) {
            Log.e(TAG, "Error generating schedule image", e);
            Toast.makeText(context, R.string.error_generating_file, Toast.LENGTH_SHORT).show();
        }
    }
}
