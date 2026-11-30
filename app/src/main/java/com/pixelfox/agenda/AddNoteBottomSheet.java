package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.ArrowKeyMovementMethod;
import android.text.method.LinkMovementMethod;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AddNoteBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_NOTE = "arg_note";
    private static final String ARG_FORCE_READ_ONLY = "arg_force_read_only";
    private EditText etNoteText;
    private EditText etNoteTitle;
    private TextView tvNoteDate;
    private View scrollContainer;
    private TextView tvTitle;
    private View btnSave;
    private View btnDelete;
    private View bottomToolbox;
    private LinearLayout colorPalette;
    private ImageButton btnBold, btnItalic, btnUnderlined, btnStrikethrough, btnBulleted, btnNumbered, btnUndo, btnRedo;
    private final List<CharSequence> undoStack = new ArrayList<>();
    private final List<CharSequence> redoStack = new ArrayList<>();
    private boolean isPerformingUndoRedo = false;
    private CharSequence lastTextState = "";
    private Note noteToEdit;
    private View noteRootLayout, dialogHeader, dragHandle;
    private int selectedColor = Color.WHITE;
    private boolean isBulletedMode = false;
    private boolean isNumberedMode = false;
    private boolean isReadOnly = false;
    private boolean isForceReadOnly = false;
    private OnNoteSavedListener listener;

    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());
    private final Runnable autosaveRunnable = () -> applySave(true);
    private boolean isDiscardedManually = false;

    // Estados de formato activo para "escribir a continuación"
    private boolean isBoldPending = false;
    private boolean isItalicPending = false;
    private boolean isUnderlinePending = false;
    private boolean isStrikethroughPending = false;

    public interface OnNoteSavedListener {
        void onNoteSaved();
    }

    public static AddNoteBottomSheet newInstance(@Nullable Note note) {
        AddNoteBottomSheet fragment = new AddNoteBottomSheet();
        if (note != null) {
            Bundle args = new Bundle();
            args.putSerializable(ARG_NOTE, note);
            fragment.setArguments(args);
        }
        return fragment;
    }

    public static AddNoteBottomSheet newInstanceForGroupNote(@NonNull Note note) {
        AddNoteBottomSheet fragment = new AddNoteBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_NOTE, note);
        args.putBoolean(ARG_FORCE_READ_ONLY, true);
        fragment.setArguments(args);
        return fragment;
    }

    public void setOnNoteSavedListener(OnNoteSavedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            noteToEdit = (Note) getArguments().getSerializable(ARG_NOTE);
            isForceReadOnly = getArguments().getBoolean(ARG_FORCE_READ_ONLY, false);
            isReadOnly = noteToEdit != null || isForceReadOnly;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_add_note, container, false);
    }

    @Override
    public int getTheme() {
        return R.style.FullScreenBottomSheetDialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null) {
            // Forzar que el Window ocupe todo el espacio disponible
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);

        if (dialog.getWindow() != null) {
            // Ajustar el comportamiento del teclado
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            // Asegurar que el fondo sea transparente para que no herede formas redondeadas con márgenes
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                // Forzar que el contenedor de Material ignore sus márgenes internos de landscape
                bottomSheet.setBackgroundResource(android.R.color.transparent);
                
                ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                bottomSheet.setLayoutParams(lp);

                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(false);

                // Eliminar el maxWidth que es el culpable de que se quede "pegado" o pequeño
                behavior.setMaxWidth(Integer.MAX_VALUE);
                behavior.setFitToContents(false);
                behavior.setExpandedOffset(0);
            }
        });

        dialog.getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleClose();
            }
        });

        return dialog;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        etNoteText = view.findViewById(R.id.et_note_text);
        etNoteTitle = view.findViewById(R.id.et_note_title);
        tvNoteDate = view.findViewById(R.id.tv_note_date);
        scrollContainer = view.findViewById(R.id.scroll_container);
        noteRootLayout = view.findViewById(R.id.note_root_layout);
        dialogHeader = view.findViewById(R.id.dialog_header);
        dragHandle = view.findViewById(R.id.drag_handle);
        tvTitle = view.findViewById(R.id.tvNoteDialogTitle);
        btnSave = view.findViewById(R.id.btn_save_note);
        btnDelete = view.findViewById(R.id.btn_delete_note);
        bottomToolbox = view.findViewById(R.id.bottom_toolbox);
        colorPalette = view.findViewById(R.id.color_palette);
        btnBold = view.findViewById(R.id.btn_format_bold);
        btnItalic = view.findViewById(R.id.btn_format_italic);
        btnUnderlined = view.findViewById(R.id.btn_format_underlined);
        btnStrikethrough = view.findViewById(R.id.btn_format_strikethrough);
        btnBulleted = view.findViewById(R.id.btn_format_bulleted);
        btnNumbered = view.findViewById(R.id.btn_format_numbered);

        setupColorPalette();

        if (noteToEdit != null) {
            if (etNoteTitle != null && noteToEdit.getTitle() != null) {
                etNoteTitle.setText(noteToEdit.getTitle());
            }
            CharSequence spanned = Html.fromHtml(noteToEdit.getText(), Html.FROM_HTML_MODE_LEGACY);

            // Recortar saltos de línea adicionales que añade Html.fromHtml
            int end = spanned.length();
            while (end > 0 && Character.isWhitespace(spanned.charAt(end - 1))) {
                end--;
            }
            etNoteText.setText(spanned.subSequence(0, end));

            // Aplicar Linkify para detectar URLs
            Linkify.addLinks(etNoteText, Linkify.ALL);

            // Mover el cursor al final del texto
            etNoteText.setSelection(etNoteText.getText().length());
            syncFormattingStates();

            selectedColor = noteToEdit.getColorInt();
        }

        updatePaletteSelection();
        updateMode();

        view.findViewById(R.id.btnClose).setOnClickListener(v -> handleClose());
        btnSave.setOnClickListener(v -> saveNote());
        btnDelete.setOnClickListener(v -> confirmDeletion());

        btnUndo = view.findViewById(R.id.btn_undo);
        btnRedo = view.findViewById(R.id.btn_redo);

        if (btnUndo != null) btnUndo.setOnClickListener(v -> performUndo());
        if (btnRedo != null) btnRedo.setOnClickListener(v -> performRedo());

        lastTextState = etNoteText.getText().toString();
        updateUndoRedoButtonStates();

        btnBold.setOnClickListener(v -> toggleBold());
        btnItalic.setOnClickListener(v -> toggleItalic());
        btnUnderlined.setOnClickListener(v -> toggleUnderline());
        btnStrikethrough.setOnClickListener(v -> toggleStrikethrough());

        btnBulleted.setOnClickListener(v -> {
            isBulletedMode = !isBulletedMode;
            if (isBulletedMode) isNumberedMode = false;

            int start = etNoteText.getSelectionStart();
            String text = etNoteText.getText().toString();
            int lineStart = start > 0 ? text.lastIndexOf('\n', start - 1) + 1 : 0;

            if (isBulletedMode) {
                String currentLine = text.substring(lineStart);
                int prefixLen = getNumberPrefixLength(currentLine);
                if (prefixLen > 0) {
                    etNoteText.getText().delete(lineStart, lineStart + prefixLen);
                }
                if (!etNoteText.getText().toString().startsWith("• ", lineStart)) {
                    etNoteText.getText().insert(lineStart, "• ");
                }
            } else {
                if (text.startsWith("• ", lineStart)) {
                    etNoteText.getText().delete(lineStart, lineStart + 2);
                }
            }
            updateButtonStates();
        });

        if (btnNumbered != null) {
            btnNumbered.setOnClickListener(v -> {
                isNumberedMode = !isNumberedMode;
                if (isNumberedMode) isBulletedMode = false;

                int start = etNoteText.getSelectionStart();
                String text = etNoteText.getText().toString();
                int lineStart = start > 0 ? text.lastIndexOf('\n', start - 1) + 1 : 0;

                if (isNumberedMode) {
                    if (text.startsWith("• ", lineStart)) {
                        etNoteText.getText().delete(lineStart, lineStart + 2);
                    }
                    String currentLine = etNoteText.getText().toString().substring(lineStart);
                    if (getNumberPrefixLength(currentLine) == 0) {
                        int nextNum = getNextLineNumber(etNoteText.getText().toString(), lineStart);
                        etNoteText.getText().insert(lineStart, nextNum + ". ");
                    }
                } else {
                    String currentLine = text.substring(lineStart);
                    int prefixLen = getNumberPrefixLength(currentLine);
                    if (prefixLen > 0) {
                        etNoteText.getText().delete(lineStart, lineStart + prefixLen);
                    }
                }
                updateButtonStates();
            });
        }

        etNoteText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Lógica de autoguardado
                autosaveHandler.removeCallbacks(autosaveRunnable);
                if (!isReadOnly) {
                    autosaveHandler.postDelayed(autosaveRunnable, 2000);
                }

                // Lógica de viñetas
                if (isBulletedMode && count == 1 && s.length() > start && s.charAt(start) == '\n') {
                    String text = s.toString();
                    int lineStart = text.lastIndexOf('\n', start - 1);
                    String lastLine = text.substring(lineStart + 1, start);
                    if (lastLine.trim().equals("•")) {
                        isBulletedMode = false;
                        etNoteText.getText().delete(lineStart + 1, start + 1);
                    } else {
                        etNoteText.getText().insert(start + 1, "• ");
                    }
                }

                // Lógica de enumeración automática
                if (isNumberedMode && count == 1 && s.length() > start && s.charAt(start) == '\n') {
                    String text = s.toString();
                    int lastLineEnd = start;
                    int lastLineStart = lastLineEnd > 0 ? text.lastIndexOf('\n', lastLineEnd - 1) + 1 : 0;
                    String lastLine = text.substring(lastLineStart, lastLineEnd);
                    int prefixLen = getNumberPrefixLength(lastLine);

                    if (prefixLen > 0 && lastLine.substring(prefixLen).trim().isEmpty()) {
                        isNumberedMode = false;
                        etNoteText.getText().delete(lastLineStart, start + 1);
                    } else {
                        int currentNum = parseNumberFromPrefix(lastLine);
                        int nextNum = currentNum > 0 ? currentNum + 1 : 1;
                        etNoteText.getText().insert(start + 1, nextNum + ". ");
                    }
                }

                // Lógica de formatos pendientes (aplicar estilo mientras se escribe o reemplaza)
                if (count > 0) {
                    applyPendingStyles(start, start + count);
                }
            }
            @Override public void afterTextChanged(Editable s) {
                if (!isPerformingUndoRedo) {
                    String currentText = s.toString();
                    if (!currentText.equals(lastTextState)) {
                        undoStack.add(new SpannableString(lastTextState));
                        if (undoStack.size() > 50) undoStack.remove(0);
                        redoStack.clear();
                        lastTextState = currentText;
                    }
                }
                // Al escribir, sincronizamos para que el estado pendiente siga al último carácter
                syncFormattingStates();
                updateButtonStates();
                updateUndoRedoButtonStates();
            }
        });

        etNoteText.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                v.performClick();
                v.postDelayed(() -> {
                    syncFormattingStates();
                    updateButtonStates();
                }, 50);
            }
            return false;
        });

        etNoteText.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                // Atajos de teclado para formato
                if (event.isCtrlPressed()) {
                    if (keyCode == KeyEvent.KEYCODE_B) {
                        toggleBold();
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_I) {
                        toggleItalic();
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_U) {
                        toggleUnderline();
                        return true;
                    }
                }
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                // Sincronizar estados tras movimiento con flechas o borrar
                syncFormattingStates();
                updateButtonStates();
            }
            return false;
        });

        etNoteText.setOnClickListener(v -> {
            if (isForceReadOnly) {
                InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(etNoteText.getWindowToken(), 0);
                return; // Bloqueo estricto de edición para notas de grupo
            }
            if (isReadOnly) {
                isReadOnly = false;
                updateMode();
            } else {
                syncFormattingStates();
                updateButtonStates();
            }
        });

        etNoteText.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) updateButtonStates();
        });

        if (!isReadOnly) {
            etNoteText.requestFocus();
        }
    }

    private void updateMode() {
        if (isReadOnly) {
            tvTitle.setText(R.string.view_note_title);
            bottomToolbox.setVisibility(View.GONE);
            btnSave.setVisibility(View.GONE);
            btnDelete.setVisibility(isForceReadOnly ? View.GONE : View.VISIBLE);
            etNoteText.setFocusable(true);
            etNoteText.setFocusableInTouchMode(false);
            etNoteText.setCursorVisible(false);
            etNoteText.setTextIsSelectable(true);
            etNoteText.setShowSoftInputOnFocus(false);

            if (etNoteTitle != null) {
                if (noteToEdit != null && noteToEdit.getTitle() != null) {
                    etNoteTitle.setText(noteToEdit.getTitle());
                }
                etNoteTitle.setFocusable(true);
                etNoteTitle.setFocusableInTouchMode(false);
                etNoteTitle.setCursorVisible(false);
                etNoteTitle.setTextIsSelectable(true);
                etNoteTitle.setShowSoftInputOnFocus(false);
            }

            if (noteToEdit != null) {
                if (noteToEdit.getTimestamp() > 0) {
                    SimpleDateFormat sdf = new SimpleDateFormat("d MMMM, yyyy - HH:mm", Locale.getDefault());
                    tvNoteDate.setText(getString(R.string.edited_on_format, sdf.format(new Date(noteToEdit.getTimestamp()))));
                } else {
                    tvNoteDate.setText(R.string.date_not_available);
                }
                tvNoteDate.setVisibility(View.VISIBLE);
            } else {
                tvNoteDate.setVisibility(View.GONE);
            }

            // Asegurar que los enlaces sean clicables en modo lectura
            etNoteText.setMovementMethod(LinkMovementMethod.getInstance());
            etNoteText.setLinksClickable(true);
            // Ocultar teclado si está visible
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etNoteText.getWindowToken(), 0);
        } else {
            tvTitle.setText(noteToEdit == null ? R.string.new_note_title : R.string.edit_note_title);
            tvNoteDate.setVisibility(View.GONE);
            bottomToolbox.setVisibility(View.VISIBLE);
            btnSave.setVisibility(View.VISIBLE);
            btnDelete.setVisibility(View.GONE);
            etNoteText.setFocusable(true);
            etNoteText.setFocusableInTouchMode(true);
            etNoteText.setCursorVisible(true);
            etNoteText.setShowSoftInputOnFocus(true);
            
            // Restaurar gestos del teclado (mover cursor con espacio, etc.)
            etNoteText.setMovementMethod(ArrowKeyMovementMethod.getInstance());

            if (etNoteTitle != null) {
                if (noteToEdit != null && noteToEdit.getTitle() != null) {
                    etNoteTitle.setText(noteToEdit.getTitle());
                }
                etNoteTitle.setFocusable(true);
                etNoteTitle.setFocusableInTouchMode(true);
                etNoteTitle.setCursorVisible(true);
                etNoteTitle.setShowSoftInputOnFocus(true);
            }

            etNoteText.requestFocus();
            // Mostrar teclado
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etNoteText, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void applyPendingStyles(int start, int end) {
        Editable editable = etNoteText.getText();
        handleStylePending(editable, start, end, Typeface.BOLD, isBoldPending);
        handleStylePending(editable, start, end, Typeface.ITALIC, isItalicPending);
        handleUnderlinePending(editable, start, end, isUnderlinePending);
        handleStrikethroughPending(editable, start, end, isStrikethroughPending);
    }

    private void handleStylePending(Editable editable, int start, int end, int style, boolean pending) {
        StyleSpan[] spans = editable.getSpans(start, end, StyleSpan.class);
        for (StyleSpan span : spans) {
            if (span.getStyle() == style) {
                int sStart = editable.getSpanStart(span);
                int sEnd = editable.getSpanEnd(span);
                editable.removeSpan(span);
                if (sStart < start) editable.setSpan(new StyleSpan(style), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (sEnd > end) editable.setSpan(new StyleSpan(style), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (pending) {
            editable.setSpan(new StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void handleUnderlinePending(Editable editable, int start, int end, boolean pending) {
        UnderlineSpan[] spans = editable.getSpans(start, end, UnderlineSpan.class);
        for (UnderlineSpan span : spans) {
            int sStart = editable.getSpanStart(span);
            int sEnd = editable.getSpanEnd(span);
            editable.removeSpan(span);
            if (sStart < start) editable.setSpan(new UnderlineSpan(), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (sEnd > end) editable.setSpan(new UnderlineSpan(), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (pending) {
            editable.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void handleStrikethroughPending(Editable editable, int start, int end, boolean pending) {
        StrikethroughSpan[] spans = editable.getSpans(start, end, StrikethroughSpan.class);
        for (StrikethroughSpan span : spans) {
            int sStart = editable.getSpanStart(span);
            int sEnd = editable.getSpanEnd(span);
            editable.removeSpan(span);
            if (sStart < start) editable.setSpan(new StrikethroughSpan(), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (sEnd > end) editable.setSpan(new StrikethroughSpan(), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (pending) {
            editable.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void resetPendingStates() {
        isBoldPending = false;
        isItalicPending = false;
        isUnderlinePending = false;
        isStrikethroughPending = false;
    }

    private void handleClose() {
        if (isReadOnly) {
            dismiss();
            return;
        }

        applySave(false);
    }

    private void confirmDeletion() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_note_title)
                .setMessage(R.string.confirm_delete_note_msg)
                .setPositiveButton(R.string.delete_label, (dialog, which) -> {
                    isDiscardedManually = true;
                    deleteNote();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void deleteNote() {
        if (noteToEdit == null) {
            dismiss();
            return;
        }
        List<Note> list = StorageHelper.loadNotes(requireContext());
        list.removeIf(n -> n.getId().equals(noteToEdit.getId()));
        StorageHelper.saveNotes(requireContext(), list);
        if (listener != null) listener.onNoteSaved();
        Toast.makeText(requireContext(), R.string.msg_note_deleted, Toast.LENGTH_SHORT).show();
        dismiss();
    }

    private void toggleBold() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start == end) {
            isBoldPending = !isBoldPending;
        } else {
            isBoldPending = toggleStyle(Typeface.BOLD);
        }
        updateButtonStates();
    }

    private void toggleItalic() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start == end) {
            isItalicPending = !isItalicPending;
        } else {
            isItalicPending = toggleStyle(Typeface.ITALIC);
        }
        updateButtonStates();
    }

    private boolean toggleStyle(int style) {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start > end) { int tmp = start; start = end; end = tmp; }
        
        Spannable spannable = etNoteText.getText();
        boolean allHaveStyle = true;
        for (int i = start; i < end; i++) {
            if (!hasStyle(spannable, i, i + 1, style)) {
                allHaveStyle = false;
                break;
            }
        }

        StyleSpan[] spans = spannable.getSpans(start, end, StyleSpan.class);
        for (StyleSpan span : spans) {
            if (span.getStyle() == style) {
                int sStart = spannable.getSpanStart(span);
                int sEnd = spannable.getSpanEnd(span);
                spannable.removeSpan(span);
                if (sStart < start) spannable.setSpan(new StyleSpan(style), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (sEnd > end) spannable.setSpan(new StyleSpan(style), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        if (!allHaveStyle) {
            spannable.setSpan(new StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return true;
        }
        return false;
    }

    private void toggleUnderline() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start > end) { int tmp = start; start = end; end = tmp; }

        if (start == end) {
            isUnderlinePending = !isUnderlinePending;
        } else {
            Spannable spannable = etNoteText.getText();
            boolean allHaveUnderline = true;
            for (int i = start; i < end; i++) {
                if (!hasUnderline(spannable, i, i + 1)) {
                    allHaveUnderline = false;
                    break;
                }
            }

            UnderlineSpan[] spans = spannable.getSpans(start, end, UnderlineSpan.class);
            for (UnderlineSpan span : spans) {
                int sStart = spannable.getSpanStart(span);
                int sEnd = spannable.getSpanEnd(span);
                spannable.removeSpan(span);
                if (sStart < start) spannable.setSpan(new UnderlineSpan(), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (sEnd > end) spannable.setSpan(new UnderlineSpan(), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (!allHaveUnderline) {
                spannable.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                isUnderlinePending = true;
            } else {
                isUnderlinePending = false;
            }
        }
        updateButtonStates();
    }

    private void toggleStrikethrough() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start > end) { int tmp = start; start = end; end = tmp; }

        if (start == end) {
            isStrikethroughPending = !isStrikethroughPending;
        } else {
            Spannable spannable = etNoteText.getText();
            boolean allHaveStrikethrough = true;
            for (int i = start; i < end; i++) {
                if (!hasStrikethrough(spannable, i, i + 1)) {
                    allHaveStrikethrough = false;
                    break;
                }
            }

            StrikethroughSpan[] spans = spannable.getSpans(start, end, StrikethroughSpan.class);
            for (StrikethroughSpan span : spans) {
                int sStart = spannable.getSpanStart(span);
                int sEnd = spannable.getSpanEnd(span);
                spannable.removeSpan(span);
                if (sStart < start) spannable.setSpan(new StrikethroughSpan(), sStart, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (sEnd > end) spannable.setSpan(new StrikethroughSpan(), end, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (!allHaveStrikethrough) {
                spannable.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                isStrikethroughPending = true;
            } else {
                isStrikethroughPending = false;
            }
        }
        updateButtonStates();
    }

    private void syncFormattingStates() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start < 0 || start != end) return;

        Spannable spannable = etNoteText.getText();
        if (spannable.length() == 0) {
            resetPendingStates();
            isBulletedMode = false;
            isNumberedMode = false;
            return;
        }

        // Si el cursor está al inicio, comprobamos el primer carácter. Si no, el anterior.
        int checkPos = (start > 0) ? start - 1 : 0;
        int checkEnd = checkPos + 1;

        isBoldPending = hasStyle(spannable, checkPos, checkEnd, Typeface.BOLD);
        isItalicPending = hasStyle(spannable, checkPos, checkEnd, Typeface.ITALIC);
        isUnderlinePending = hasUnderline(spannable, checkPos, checkEnd);
        isStrikethroughPending = hasStrikethrough(spannable, checkPos, checkEnd);
        
        isBulletedMode = isCurrentLineBulleted();
        isNumberedMode = isCurrentLineNumbered();
    }

    private boolean hasStyle(Spannable spannable, int start, int end, int style) {
        if (start < 0 || end > spannable.length() || start > end) return false;
        if (start == end) {
            if (start == 0) return false;
            return hasStyle(spannable, start - 1, start, style);
        }
        for (int i = start; i < end; i++) {
            StyleSpan[] spans = spannable.getSpans(i, i + 1, StyleSpan.class);
            boolean found = false;
            for (StyleSpan s : spans) {
                if (s.getStyle() == style) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private boolean hasUnderline(Spannable spannable, int start, int end) {
        if (start < 0 || end > spannable.length() || start > end) return false;
        if (start == end) {
            if (start == 0) return false;
            return hasUnderline(spannable, start - 1, start);
        }
        for (int i = start; i < end; i++) {
            UnderlineSpan[] spans = spannable.getSpans(i, i + 1, UnderlineSpan.class);
            if (spans.length == 0) return false;
        }
        return true;
    }

    private boolean hasStrikethrough(Spannable spannable, int start, int end) {
        if (start < 0 || end > spannable.length() || start > end) return false;
        if (start == end) {
            if (start == 0) return false;
            return hasStrikethrough(spannable, start - 1, start);
        }
        for (int i = start; i < end; i++) {
            StrikethroughSpan[] spans = spannable.getSpans(i, i + 1, StrikethroughSpan.class);
            if (spans.length == 0) return false;
        }
        return true;
    }

    private boolean isCurrentLineBulleted() {
        int pos = etNoteText.getSelectionStart();
        if (pos < 0) return false;
        String text = etNoteText.getText().toString();
        int lineStart = pos > 0 ? text.lastIndexOf('\n', pos - 1) + 1 : 0;
        if (text.length() >= lineStart + 2) {
            return text.substring(lineStart, lineStart + 2).equals("• ");
        }
        return false;
    }

    private int getNumberPrefixLength(String line) {
        if (line == null) return 0;
        int dotIdx = line.indexOf(". ");
        if (dotIdx > 0 && dotIdx <= 4) {
            String numPart = line.substring(0, dotIdx);
            if (numPart.matches("\\d+")) {
                return dotIdx + 2;
            }
        }
        return 0;
    }

    private int parseNumberFromPrefix(String line) {
        int prefixLen = getNumberPrefixLength(line);
        if (prefixLen > 0) {
            try {
                return Integer.parseInt(line.substring(0, prefixLen - 2));
            } catch (Exception ignored) {}
        }
        return 0;
    }

    private int getNextLineNumber(String fullText, int currentLineStart) {
        if (currentLineStart <= 0) return 1;
        int prevLineEnd = currentLineStart - 1;
        int prevLineStart = prevLineEnd > 0 ? fullText.lastIndexOf('\n', prevLineEnd - 1) + 1 : 0;
        String prevLine = fullText.substring(prevLineStart, prevLineEnd);
        int prevNum = parseNumberFromPrefix(prevLine);
        return prevNum > 0 ? prevNum + 1 : 1;
    }

    private boolean isCurrentLineNumbered() {
        int pos = etNoteText.getSelectionStart();
        if (pos < 0) return false;
        String text = etNoteText.getText().toString();
        int lineStart = pos > 0 ? text.lastIndexOf('\n', pos - 1) + 1 : 0;
        if (text.length() > lineStart) {
            String currentLine = text.substring(lineStart);
            return getNumberPrefixLength(currentLine) > 0;
        }
        return false;
    }

    private void updateButtonStates() {
        int start = etNoteText.getSelectionStart();
        int end = etNoteText.getSelectionEnd();
        if (start < 0) return;

        boolean isBold, isItalic, isUnderlined, isStrikethrough;

        if (start == end) {
            isBold = isBoldPending;
            isItalic = isItalicPending;
            isUnderlined = isUnderlinePending;
            isStrikethrough = isStrikethroughPending;
        } else {
            Spannable spannable = etNoteText.getText();
            isBold = hasStyle(spannable, start, end, Typeface.BOLD);
            isItalic = hasStyle(spannable, start, end, Typeface.ITALIC);
            isUnderlined = hasUnderline(spannable, start, end);
            isStrikethrough = hasStrikethrough(spannable, start, end);
        }

        highlightButton(btnBold, isBold);
        highlightButton(btnItalic, isItalic);
        highlightButton(btnUnderlined, isUnderlined);
        highlightButton(btnStrikethrough, isStrikethrough);
        highlightButton(btnBulleted, isBulletedMode);
        if (btnNumbered != null) highlightButton(btnNumbered, isNumberedMode);
    }

    private void updateUndoRedoButtonStates() {
        if (btnUndo != null) {
            boolean canUndo = !undoStack.isEmpty();
            btnUndo.setEnabled(canUndo);
            btnUndo.setAlpha(canUndo ? 1.0f : 0.4f);
        }
        if (btnRedo != null) {
            boolean canRedo = !redoStack.isEmpty();
            btnRedo.setEnabled(canRedo);
            btnRedo.setAlpha(canRedo ? 1.0f : 0.4f);
        }
    }

    private void performUndo() {
        if (!undoStack.isEmpty()) {
            isPerformingUndoRedo = true;
            redoStack.add(new SpannableString(etNoteText.getText()));
            CharSequence previous = undoStack.remove(undoStack.size() - 1);
            etNoteText.setText(previous);
            etNoteText.setSelection(etNoteText.getText().length());
            isPerformingUndoRedo = false;
            lastTextState = etNoteText.getText().toString();
            updateUndoRedoButtonStates();
        }
    }

    private void performRedo() {
        if (!redoStack.isEmpty()) {
            isPerformingUndoRedo = true;
            undoStack.add(new SpannableString(etNoteText.getText()));
            CharSequence next = redoStack.remove(redoStack.size() - 1);
            etNoteText.setText(next);
            etNoteText.setSelection(etNoteText.getText().length());
            isPerformingUndoRedo = false;
            lastTextState = etNoteText.getText().toString();
            updateUndoRedoButtonStates();
        }
    }

    private void highlightButton(ImageButton btn, boolean active) {
        Context context = getContext();
        if (context == null) return;

        if (active) {
            // Colores dinámicos para estado activo (Material 3)
            int containerColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY);
            int onContainerColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimaryContainer, Color.WHITE);
            
            btn.setImageTintList(ColorStateList.valueOf(onContainerColor));
            
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12, getResources().getDisplayMetrics()));
            shape.setColor(containerColor);
            btn.setBackground(shape);
        } else {
            // Color dinámico para estado inactivo
            int iconColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            btn.setBackground(null);
            btn.setImageTintList(ColorStateList.valueOf(iconColor));
        }
    }

    private void setupColorPalette() {
        final int[] colors = {Color.WHITE, Color.parseColor("#FFCDD2"), Color.parseColor("#E1BEE7"),
                Color.parseColor("#D1C4E9"), Color.parseColor("#BBDEFB"), Color.parseColor("#C8E6C9"),
                Color.parseColor("#FFF9C4"), Color.parseColor("#FFE0B2")};
        boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int size = isLandscape ? 70 : 90;
        int margin = isLandscape ? 8 : 16;

        for (int color : colors) {
            View colorView = new View(requireContext());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(margin, margin, margin, margin);
            colorView.setLayoutParams(params);
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.OVAL);
            drawable.setColor(color);
            colorView.setBackground(drawable);
            colorView.setElevation(2);
            colorView.setOnClickListener(v -> {
                selectedColor = color;
                updatePaletteSelection();
            });
            colorPalette.addView(colorView);
        }
    }

    private void updatePaletteSelection() {
        Context context = getContext();
        if (context == null) return;

        // Si cambia el color, programar autoguardado
        if (!isReadOnly) {
            autosaveHandler.removeCallbacks(autosaveRunnable);
            autosaveHandler.postDelayed(autosaveRunnable, 1000);
        }

        for (int i = 0; i < colorPalette.getChildCount(); i++) {
            View v = colorPalette.getChildAt(i);
            GradientDrawable d = (GradientDrawable) v.getBackground();
            int viewColor = d.getColor().getDefaultColor();

            if (viewColor == selectedColor) {
                d.setStroke(6, MaterialColors.getColor(v, com.google.android.material.R.attr.colorPrimary));
                v.setScaleX(1.1f);
                v.setScaleY(1.1f);
            } else {
                d.setStroke(2, Color.parseColor("#EEEEEE"));
                v.setScaleX(1.0f);
                v.setScaleY(1.0f);
            }
        }

        // Color de la "hoja" de la nota
        if (scrollContainer != null) {
            scrollContainer.setBackgroundColor(selectedColor);
        }

        // El header, el contenedor principal y la barra de herramientas usan el color de superficie dinámico
        int surfaceColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int toolboxColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerLow, surfaceColor);

        if (noteRootLayout != null) {
            noteRootLayout.setBackgroundResource(R.drawable.bottom_sheet_background);
            noteRootLayout.setBackgroundTintList(ColorStateList.valueOf(surfaceColor));
        }

        if (bottomToolbox != null) {
            bottomToolbox.setBackgroundColor(toolboxColor);
        }

        int textColor = ColorUtils.calculateLuminance(selectedColor) > 0.5 ? Color.BLACK : Color.WHITE;
        etNoteText.setTextColor(textColor);
        etNoteText.setHintTextColor(Color.argb(128, Color.red(textColor), Color.green(textColor), Color.blue(textColor)));
        
        if (etNoteTitle != null) {
            etNoteTitle.setTextColor(textColor);
            etNoteTitle.setHintTextColor(Color.argb(128, Color.red(textColor), Color.green(textColor), Color.blue(textColor)));
        }
        
        if (tvNoteDate != null) {
            tvNoteDate.setTextColor(textColor);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Drawable cursor = ContextCompat.getDrawable(context, R.drawable.black_cursor);
            if (cursor != null) {
                cursor.setTint(textColor);
                etNoteText.setTextCursorDrawable(cursor);
                if (etNoteTitle != null) etNoteTitle.setTextCursorDrawable(cursor);
            }
        }

        // Ajustar colores de los botones del header según el modo del sistema (Colores dinámicos)
        int iconColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int primaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        
        if (dialogHeader != null) {
            ImageButton btnClose = dialogHeader.findViewById(R.id.btnClose);
            if (btnClose != null) btnClose.setColorFilter(iconColor);
            
            tvTitle.setTextColor(iconColor);
            
            if (btnSave instanceof TextView) {
                ((TextView) btnSave).setTextColor(primaryColor);
            }
        }
    }

    private void saveNote() {
        applySave(false);
    }

    private void applySave(boolean silent) {
        if (isReadOnly || isDiscardedManually || !isAdded()) return;

        String plainText = etNoteText.getText().toString().trim();
        String titleText = etNoteTitle != null ? etNoteTitle.getText().toString().trim() : "";
        String htmlText = Html.toHtml(etNoteText.getText());
        List<Note> list = StorageHelper.loadNotes(requireContext());

        if (TextUtils.isEmpty(plainText) && TextUtils.isEmpty(titleText)) {
            if (noteToEdit != null) {
                list.removeIf(n -> n.getId().equals(noteToEdit.getId()));
                StorageHelper.saveNotes(requireContext(), list);
                if (listener != null) listener.onNoteSaved();
                noteToEdit = null;
            }
            if (!silent) dismiss();
            return;
        }

        if (noteToEdit == null) {
            noteToEdit = new Note(htmlText, selectedColor);
            noteToEdit.setTitle(titleText);
            list.add(0, noteToEdit);
        } else {
            boolean hasChanged = !htmlText.equals(noteToEdit.getText()) || !titleText.equals(noteToEdit.getTitle()) || selectedColor != noteToEdit.getColorInt();

            if (hasChanged) {
                boolean found = false;
                for (Note n : list) {
                    if (n.getId() != null && n.getId().equals(noteToEdit.getId())) {
                        n.setText(htmlText);
                        n.setTitle(titleText);
                        n.setColorInt(selectedColor);
                        n.setTimestamp(System.currentTimeMillis());
                        found = true;
                        break;
                    }
                }
                // Actualizar referencia local
                noteToEdit.setText(htmlText);
                noteToEdit.setTitle(titleText);
                noteToEdit.setColorInt(selectedColor);
                noteToEdit.setTimestamp(System.currentTimeMillis());
                
                if (!found) {
                    list.add(0, noteToEdit);
                }
            } else if (silent) {
                return;
            }
        }

        StorageHelper.saveNotes(requireContext(), list);
        if (listener != null) listener.onNoteSaved();
        if (!silent) dismiss();
    }

    @Override
    public void onDestroyView() {
        autosaveHandler.removeCallbacks(autosaveRunnable);
        super.onDestroyView();
    }
}
