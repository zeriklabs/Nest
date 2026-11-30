package com.pixelfox.agenda;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class RecentNotesAdapter extends RecyclerView.Adapter<RecentNotesAdapter.ViewHolder> {

    private List<Note> noteList;
    private final OnNoteInteractionListener listener;

    public interface OnNoteInteractionListener {
        void onNoteClick(Note note);
    }

    public void updateList(List<Note> newList) {
        this.noteList = newList;
        notifyDataSetChanged();
    }

    public RecentNotesAdapter(List<Note> noteList, OnNoteInteractionListener listener) {
        this.noteList = noteList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recent_note, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Note note = noteList.get(position);
        holder.bind(note, listener);
    }

    @Override
    public int getItemCount() {
        return noteList.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvNoteText;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvNoteText = itemView.findViewById(R.id.tvNoteText);
        }

        public void bind(final Note note, final OnNoteInteractionListener listener) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                tvNoteText.setText(Html.fromHtml(note.getText(), Html.FROM_HTML_MODE_COMPACT));
            } else {
                tvNoteText.setText(Html.fromHtml(note.getText()));
            }

            // Habilitar enlaces y configurar para que no bloqueen el clic de la nota
            Linkify.addLinks(tvNoteText, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES);
            tvNoteText.setMovementMethod(LinkMovementMethod.getInstance());
            
            // Importante: Redirigir clics normales al contenedor padre
            tvNoteText.setOnClickListener(v -> itemView.performClick());

            int noteColor = note.getColorInt();
            GradientDrawable background = (GradientDrawable) itemView.getBackground().mutate();
            background.setColor(noteColor);

            if (ColorUtils.calculateLuminance(noteColor) > 0.5) {
                tvNoteText.setTextColor(Color.BLACK);
                tvNoteText.setLinkTextColor(Color.BLUE);
            } else {
                tvNoteText.setTextColor(Color.WHITE);
                tvNoteText.setLinkTextColor(Color.CYAN);
            }

            itemView.setOnClickListener(v -> listener.onNoteClick(note));
        }
    }
}
