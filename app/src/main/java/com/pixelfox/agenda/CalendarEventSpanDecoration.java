package com.pixelfox.agenda;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Dibuja barras continuas para eventos de varios días, eventos de todo el día y eventos con hora
 * directamente sobre la cuadrícula semanal de 7 columnas del calendario.
 *
 * <ul>
 *   <li><b>Varios días</b>: barra sólida continua en {@code colorPrimary} que abarca todos los días
 *       de la semana con el título legible a lo ancho de todo el segmento.</li>
 *   <li><b>Todo el día (1 día)</b>: pastilla sólida en {@code colorTertiary}.</li>
 *   <li><b>Con hora (1 día)</b>: pastilla tonal suave con franja lateral acentuada de 3dp.</li>
 *   <li><b>Pasados / completados</b>: tono neutro atenuado con texto tachado.</li>
 * </ul>
 */
public class CalendarEventSpanDecoration extends RecyclerView.ItemDecoration {

    private static final int TOTAL_CELLS = 42;
    private static final int DAYS_PER_WEEK = 7;

    private final float density;
    private final int primaryColor;
    private final int onPrimaryColor;
    private final int tertiaryColor;
    private final int onTertiaryColor;
    private final int errorColor;
    private final int onErrorColor;
    private final int onSurfaceColor;
    private final int onSurfaceVariantColor;
    private final int outlineColor;
    private final int mutedFillColor;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private final RectF stripeRect = new RectF();
    private final Path pillPath = new Path();
    private final float[] cornerRadii = new float[8];
    private final View[] viewsByPos = new View[TOTAL_CELLS];

    private List<CalendarDay> days = Collections.emptyList();

    public CalendarEventSpanDecoration(@NonNull Context context) {
        this.density = context.getResources().getDisplayMetrics().density;

        this.primaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        this.onPrimaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        this.tertiaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorTertiary, Color.parseColor("#2E7D32"));
        this.onTertiaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnTertiary, Color.WHITE);
        this.errorColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorError, Color.parseColor("#D32F2F"));
        this.onErrorColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnError, Color.WHITE);
        this.onSurfaceColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        this.onSurfaceVariantColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY);
        this.outlineColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutline, Color.GRAY);
        this.mutedFillColor = MaterialColors.getColor(
                context,
                com.google.android.material.R.attr.colorSurfaceContainerHighest,
                ColorUtils.setAlphaComponent(outlineColor, 48)
        );

        fillPaint.setStyle(Paint.Style.FILL);
        accentPaint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.DEFAULT);
    }

    public void setDays(List<CalendarDay> days) {
        this.days = days != null ? days : Collections.emptyList();
    }

    @Override
    public void onDrawOver(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (days.isEmpty()) return;

        Arrays.fill(viewsByPos, null);

        int childCount = parent.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(child);
            if (pos >= 0 && pos < TOTAL_CELLS) {
                viewsByPos[pos] = child;
            }
        }

        int limit = Math.min(days.size(), TOTAL_CELLS);
        float radius = 5.5f * density;
        float horizontalInset = 2.5f * density;
        float stripeWidth = 3f * density;

        for (int pos = 0; pos < limit; pos++) {
            CalendarDay day = days.get(pos);
            List<CalendarDay.EventBar> bars = day.getStartingBars();
            if (bars.isEmpty()) continue;

            View startView = viewsByPos[pos];
            if (startView == null) continue;

            int rowEndPos = (pos / DAYS_PER_WEEK) * DAYS_PER_WEEK + (DAYS_PER_WEEK - 1);
            int cellHeight = startView.getHeight();
            if (cellHeight <= 0) continue;

            boolean compact = cellHeight < (64f * density);
            float topOffset = compact ? (22f * density) : (31f * density);
            float laneGap = compact ? (2f * density) : (3f * density);
            float barHeight = compact
                    ? Math.max(12f * density, (cellHeight - topOffset - laneGap - 3f * density) / 2f)
                    : (18f * density);

            for (CalendarDay.EventBar bar : bars) {
                int endPos = Math.min(pos + bar.getSpanCols() - 1, rowEndPos);
                View endView = viewsByPos[endPos];

                float rawLeft = startView.getLeft();
                float rawRight = endView != null
                        ? endView.getRight()
                        : rawLeft + (startView.getWidth() * bar.getSpanCols());

                float left = rawLeft + (bar.continuesLeft() ? 0f : horizontalInset);
                float right = rawRight - (bar.continuesRight() ? 0f : horizontalInset);
                if (right <= left) continue;

                float top = startView.getTop() + topOffset + bar.getLane() * (barHeight + laneGap);
                float bottom = top + barHeight;
                if (bottom > startView.getBottom() - density) {
                    bottom = startView.getBottom() - density;
                }
                if (bottom <= top) continue;

                barRect.set(left, top, right, bottom);

                float leftRadius = bar.continuesLeft() ? 0f : radius;
                float rightRadius = bar.continuesRight() ? 0f : radius;
                cornerRadii[0] = leftRadius;
                cornerRadii[1] = leftRadius;
                cornerRadii[2] = rightRadius;
                cornerRadii[3] = rightRadius;
                cornerRadii[4] = rightRadius;
                cornerRadii[5] = rightRadius;
                cornerRadii[6] = leftRadius;
                cornerRadii[7] = leftRadius;

                pillPath.reset();
                pillPath.addRoundRect(barRect, cornerRadii, Path.Direction.CW);

                float alphaFactor = bar.isAllOutOfMonth() ? 0.45f : 1.0f;
                boolean isTimedSingleDay = !bar.isMultiDay() && !bar.isAllDay();

                int bgColor;
                int fgColor;
                int stripeColor = 0;

                if (isTimedSingleDay) {
                    if (bar.isPastOrDone()) {
                        stripeColor = outlineColor;
                        bgColor = ColorUtils.setAlphaComponent(outlineColor, 34);
                        fgColor = onSurfaceVariantColor;
                    } else if (bar.isUrgent()) {
                        stripeColor = errorColor;
                        bgColor = ColorUtils.setAlphaComponent(errorColor, 46);
                        fgColor = onSurfaceColor;
                    } else {
                        stripeColor = tertiaryColor;
                        bgColor = ColorUtils.setAlphaComponent(tertiaryColor, 46);
                        fgColor = onSurfaceColor;
                    }
                } else {
                    // Varios días (Primary) o Todo el día de 1 día (Tertiary) -> pastilla sólida
                    if (bar.isPastOrDone()) {
                        bgColor = mutedFillColor;
                        fgColor = onSurfaceVariantColor;
                    } else if (bar.isUrgent()) {
                        bgColor = errorColor;
                        fgColor = onErrorColor;
                    } else if (bar.isMultiDay()) {
                        bgColor = primaryColor;
                        fgColor = onPrimaryColor;
                    } else {
                        bgColor = tertiaryColor;
                        fgColor = onTertiaryColor;
                    }
                }

                fillPaint.setColor(applyAlpha(bgColor, alphaFactor));

                int saveCount = canvas.save();
                canvas.clipPath(pillPath);
                canvas.drawPath(pillPath, fillPaint);

                if (isTimedSingleDay) {
                    accentPaint.setColor(applyAlpha(stripeColor, alphaFactor));
                    stripeRect.set(left, top, left + stripeWidth, bottom);
                    canvas.drawRect(stripeRect, accentPaint);
                }

                // Título del evento abarcando el ancho completo de la barra
                float textPadStart = isTimedSingleDay ? (stripeWidth + 3.5f * density) : (5f * density);
                float textPadEnd = 4f * density;
                float availableWidth = (right - left) - textPadStart - textPadEnd;
                if (availableWidth > 6f * density && !bar.getTitle().isEmpty()) {
                    textPaint.setColor(applyAlpha(fgColor, bar.isPastOrDone() ? alphaFactor * 0.8f : alphaFactor));
                    textPaint.setTextSize(barHeight * 0.58f);
                    textPaint.setFakeBoldText(!isTimedSingleDay);
                    textPaint.setStrikeThruText(bar.isPastOrDone());

                    CharSequence ellipsized = TextUtils.ellipsize(
                            bar.getTitle(),
                            textPaint,
                            availableWidth,
                            TextUtils.TruncateAt.END
                    );
                    Paint.FontMetrics fm = textPaint.getFontMetrics();
                    float baseline = barRect.centerY() - (fm.ascent + fm.descent) / 2f;
                    canvas.drawText(ellipsized, 0, ellipsized.length(), left + textPadStart, baseline, textPaint);
                }

                canvas.restoreToCount(saveCount);
            }
        }
    }

    private static int applyAlpha(int color, float factor) {
        if (factor >= 0.999f) return color;
        int newAlpha = Math.round(Color.alpha(color) * factor);
        return ColorUtils.setAlphaComponent(color, Math.max(0, Math.min(255, newAlpha)));
    }
}
