package com.pixelfox.agenda;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class NotesFragment extends Fragment {

    private RecyclerView rvNotes;
    private NotesAdapter notesAdapter;
    private List<Note> noteList;
    private ListenerRegistration realTimeSync;
    private LinearLayout emptyState;
    private View searchBarLayout;
    private EditText etSearchNotes;
    private View btnSearchNotes;
    private View tvNotesTitle;
    private View btnCloseSearch;
    private SharedViewModel sharedViewModel;
    private int lastFabClickCount = -1;
    private boolean isTourShowing = false;
    private Runnable tourRunnable;
    private final Handler tourHandler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_notes, container, false);

        rvNotes = view.findViewById(R.id.rv_notes);
        emptyState = view.findViewById(R.id.empty_state_notes);
        searchBarLayout = view.findViewById(R.id.searchBarLayout);
        etSearchNotes = view.findViewById(R.id.et_search_notes);
        btnSearchNotes = view.findViewById(R.id.btn_search_notes);
        tvNotesTitle = view.findViewById(R.id.tv_notes_title);
        btnCloseSearch = view.findViewById(R.id.btn_close_search);

        if (btnSearchNotes != null) {
            btnSearchNotes.setOnClickListener(v -> openSearch());
        }

        if (btnCloseSearch != null) {
            btnCloseSearch.setOnClickListener(v -> closeSearch());
        }

        if (etSearchNotes != null) {
            etSearchNotes.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterNotes(s.toString().trim());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            etSearchNotes.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                    return true;
                }
                return false;
            });
        }

        // Carga inmediata de datos para evitar parpadeos
        loadNotes();
        setupRecyclerView();
        updateEmptyState();

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        
        // Inicializar el contador con el valor actual para ignorar clics pasados
        Integer currentCount = sharedViewModel.getFabClickCount().getValue();
        if (currentCount != null) lastFabClickCount = currentCount;

        sharedViewModel.getFabClickCount().observe(getViewLifecycleOwner(), count -> {
            if (count != null && count > lastFabClickCount) {
                lastFabClickCount = count;
                if (isAdded() && NavHostFragment.findNavController(this).getCurrentDestination().getId() == R.id.nav_notes) {
                    showNoteBottomSheet(null);
                }
            }
        });

        // Retrasar carga pesada (Sync) para no bloquear la animación de entrada
        view.post(() -> {
            if (isAdded()) {
                if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                    realTimeSync = StorageHelper.startRealTimeSync(requireContext(), this::loadNotesAndRefresh);
                }
                checkAndShowTour();
            }
        });

        if (getArguments() != null && getArguments().getBoolean("open_dialog", false)) {
            getArguments().putBoolean("open_dialog", false);
            view.post(() -> showNoteBottomSheet(null));
        }

        return view;
    }

    private void setupRecyclerView() {
        notesAdapter = new NotesAdapter(noteList, new NotesAdapter.OnNoteInteractionListener() {
            @Override
            public void onNoteMenuClick(View view, int position) {
                showPopupMenu(view, position);
            }

            @Override
            public void onNoteClick(int position) {
                showNoteBottomSheet(noteList.get(position));
            }
        });
        int orientation = getResources().getConfiguration().orientation;
        int spanCount = (orientation == Configuration.ORIENTATION_LANDSCAPE) ? 4 : 2;
        rvNotes.setLayoutManager(new GridLayoutManager(getContext(), spanCount));
        rvNotes.setAdapter(notesAdapter);
    }

    private void showPopupMenu(View view, int position) {
        PopupMenu popup = new PopupMenu(getContext(), view);
        popup.getMenuInflater().inflate(R.menu.list_item_menu, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.menu_edit) {
                showNoteBottomSheet(noteList.get(position));
                return true;
            } else if (itemId == R.id.menu_delete) {
                noteList.remove(position);
                saveNotes();
                notesAdapter.notifyItemRemoved(position);
                updateEmptyState();
                return true;
            }
            return false;
        });
        popup.show();
    }

    public void showNoteBottomSheet(@Nullable Note note) {
        AddNoteBottomSheet bottomSheet = AddNoteBottomSheet.newInstance(note);
        bottomSheet.setOnNoteSavedListener(() -> {
            loadNotes();
            if (notesAdapter != null) {
                notesAdapter.updateList(noteList);
            }
            updateEmptyState();
        });
        bottomSheet.show(getChildFragmentManager(), "AddNoteBottomSheet");
    }

    private void loadNotesAndRefresh() {
        loadNotes();
        if (notesAdapter != null) {
            notesAdapter.updateList(noteList);
        }
        updateEmptyState();
    }

    private void saveNotes() {
        StorageHelper.saveNotes(requireContext(), noteList);
    }

    private void loadNotes() {
        // Intentar usar caché de memoria primero
        noteList = StorageHelper.getMemoryNotes();
        
        if (noteList == null) {
            new Thread(() -> {
                List<Note> notes = StorageHelper.loadNotes(requireContext());
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        noteList = notes;
                        noteList.sort((n1, n2) -> Long.compare(n2.getTimestamp(), n1.getTimestamp()));
                        if (notesAdapter != null) {
                            notesAdapter.updateList(noteList);
                        }
                        updateEmptyState();
                    });
                }
            }).start();
        } else {
            // Ordenar por fecha de edición (timestamp) de forma descendente
            noteList.sort((n1, n2) -> Long.compare(n2.getTimestamp(), n1.getTimestamp()));
        }
    }

    private void updateEmptyState() {
        if (emptyState == null) return;
        if (noteList == null || noteList.isEmpty()) {
            emptyState.setVisibility(View.VISIBLE);
            rvNotes.setVisibility(View.GONE);
        } else {
            emptyState.setVisibility(View.GONE);
            rvNotes.setVisibility(View.VISIBLE);
        }
    }

    private void openSearch() {
        if (tvNotesTitle != null) tvNotesTitle.setVisibility(View.GONE);
        if (btnSearchNotes != null) btnSearchNotes.setVisibility(View.GONE);
        if (searchBarLayout != null) {
            searchBarLayout.setVisibility(View.VISIBLE);
            if (etSearchNotes != null) {
                etSearchNotes.requestFocus();
                InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(etSearchNotes, InputMethodManager.SHOW_IMPLICIT);
            }
        }
    }

    private void closeSearch() {
        if (etSearchNotes != null) {
            etSearchNotes.setText("");
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etSearchNotes.getWindowToken(), 0);
        }
        if (searchBarLayout != null) searchBarLayout.setVisibility(View.GONE);
        if (tvNotesTitle != null) tvNotesTitle.setVisibility(View.VISIBLE);
        if (btnSearchNotes != null) btnSearchNotes.setVisibility(View.VISIBLE);
        loadNotesAndRefresh();
    }

    private void filterNotes(String query) {
        if (noteList == null) return;
        List<Note> allNotes = StorageHelper.loadNotes(requireContext());
        if (allNotes == null) return;

        if (query.isEmpty()) {
            noteList = allNotes;
        } else {
            List<Note> filtered = new ArrayList<>();
            String lowerQuery = query.toLowerCase();
            for (Note note : allNotes) {
                if ((note.getText() != null && note.getText().toLowerCase().contains(lowerQuery)) ||
                    (note.getTitle() != null && note.getTitle().toLowerCase().contains(lowerQuery)) ||
                    (note.getAuthor() != null && note.getAuthor().toLowerCase().contains(lowerQuery)) ||
                    (note.getContent() != null && note.getContent().toLowerCase().contains(lowerQuery))) {
                    filtered.add(note);
                }
            }
            noteList = filtered;
        }
        noteList.sort((n1, n2) -> Long.compare(n2.getTimestamp(), n1.getTimestamp()));
        if (notesAdapter != null) {
            notesAdapter.updateList(noteList);
        }
        updateEmptyState();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (tourRunnable != null) tourHandler.removeCallbacks(tourRunnable);
        if (isTourShowing && sharedViewModel != null) {
            sharedViewModel.setIsAnyTourActive(false);
        }
        if (realTimeSync != null) {
            realTimeSync.remove();
        }
    }

    private void checkAndShowTour() {
        if (!isAdded() || isTourShowing) return;

        // Bloquear si ya hay un tour activo de otra pestaña
        if (sharedViewModel != null && Boolean.TRUE.equals(sharedViewModel.getIsAnyTourActive().getValue())) {
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE);
        if (prefs.getBoolean("tour_shown", false) && !prefs.getBoolean("tour_notes_shown", false)) {
            isTourShowing = true;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(true);
            showNotesTour();
        }
    }

    private void showNotesTour() {
        if (!isAdded() || getView() == null) {
            isTourShowing = false;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
            return;
        }

        tourRunnable = () -> {
            if (!isAdded()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(true);

            View view = getView();
            if (view == null) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            View fab = requireActivity().findViewById(R.id.fab_new_task);
            View title = view.findViewById(R.id.tv_notes_title);

            List<TapTarget> targets = new ArrayList<>();

            if (title != null) {
                targets.add(TapTarget.forView(title, getString(R.string.tour_notes_title_own), getString(R.string.tour_notes_desc_own))
                        .outerCircleColor(R.color.md_theme_light_primary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .targetRadius(35)
                        .outerCircleAlpha(0.96f));
            }

            if (fab != null) {
                targets.add(TapTarget.forView(fab, getString(R.string.tour_notes_new_title), getString(R.string.tour_notes_new_desc))
                        .outerCircleColor(R.color.md_theme_light_secondary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .outerCircleAlpha(0.96f));
            }

            if (targets.isEmpty()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            new TapTargetSequence(requireActivity())
                    .targets(targets)
                    .listener(new TapTargetSequence.Listener() {
                        @Override
                        public void onSequenceFinish() {
                            if (isAdded()) {
                                requireActivity().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
                                        .edit().putBoolean("tour_notes_shown", true).apply();
                                StorageHelper.updateTourStatusInCloud(StorageHelper.TOUR_NOTES_SHOWN_KEY, true);
                            }
                            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                            isTourShowing = false;
                        }
                        @Override public void onSequenceStep(TapTarget lastTarget, boolean targetClicked) {}
                        @Override public void onSequenceCanceled(TapTarget lastTarget) {
                            onSequenceFinish();
                        }
                    }).start();
        };
        tourHandler.postDelayed(tourRunnable, 800);
    }
}
