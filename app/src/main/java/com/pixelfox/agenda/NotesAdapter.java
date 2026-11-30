package com.pixelfox.agenda;

import android.os.Build;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.List;

public class NotesAdapter extends RecyclerView.Adapter<NotesAdapter.ViewHolder> {

    private List<Note> noteList;
    private final OnNoteInteractionListener interactionListener;

    public interface OnNoteInteractionListener {
        void onNoteMenuClick(View view, int position);
        void onNoteClick(int position);
    }

    public NotesAdapter(List<Note> noteList, OnNoteInteractionListener interactionListener) {
        this.noteList = noteList;
        this.interactionListener = interactionListener;
    }

    public void updateList(List<Note> newList) {
        this.noteList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.note_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Note note = noteList.get(position);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            holder.tvNoteText.setText(Html.fromHtml(note.getText(), Html.FROM_HTML_MODE_COMPACT));
        } else {
            //noinspection deprecation
            holder.tvNoteText.setText(Html.fromHtml(note.getText()));
        }
        
        // Habilitar enlaces en las notas
        Linkify.addLinks(holder.tvNoteText, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES | Linkify.PHONE_NUMBERS);
        holder.tvNoteText.setMovementMethod(LinkMovementMethod.getInstance());
        holder.tvNoteText.setLinkTextColor(holder.itemView.getContext().getResources().getColor(android.R.color.holo_blue_dark));
        
        // Redirigir clics que no sean en enlaces al contenedor de la nota
        holder.tvNoteText.setOnClickListener(v -> holder.itemView.performClick());
        
        holder.cardView.setCardBackgroundColor(note.getColorInt());

        holder.btnNoteMenu.setOnClickListener(v -> {
            if (interactionListener != null) {
                interactionListener.onNoteMenuClick(v, holder.getAdapterPosition());
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (interactionListener != null) {
                interactionListener.onNoteClick(holder.getAdapterPosition());
            }
        });
    }

    @Override
    public int getItemCount() {
        return noteList != null ? noteList.size() : 0;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        MaterialCardView cardView;
        TextView tvNoteText;
        ImageButton btnNoteMenu;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = itemView.findViewById(R.id.note_card);
            tvNoteText = itemView.findViewById(R.id.tv_note_text);
            btnNoteMenu = itemView.findViewById(R.id.btn_note_menu);
        }
    }
}
