package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public class JoinGroupDialog extends BottomSheetDialogFragment {

    public interface OnGroupJoinListener {
        void onJoinGroup(String inviteCode);
    }

    private OnGroupJoinListener listener;

    public void setOnGroupJoinListener(OnGroupJoinListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                
                if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                    behavior.setSkipCollapsed(true);
                    ViewGroup.LayoutParams layoutParams = bottomSheet.getLayoutParams();
                    if (layoutParams != null) {
                        layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    }
                    bottomSheet.setLayoutParams(layoutParams);
                } else {
                    // En vertical, permitimos que se ajuste al contenido automáticamente
                    behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                }
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_join_group, container, false);

        EditText etInviteCode = view.findViewById(R.id.etInviteCode);
        View btnCancel = view.findViewById(R.id.btnCancelJoin);
        View btnJoin = view.findViewById(R.id.btnJoin);

        btnCancel.setOnClickListener(v -> dismiss());

        btnJoin.setOnClickListener(v -> {
            String code = etInviteCode.getText().toString().trim().toUpperCase();
            if (code.length() < 6) {
                Toast.makeText(getContext(), R.string.error_invalid_code_length, Toast.LENGTH_SHORT).show();
            } else {
                if (listener != null) {
                    listener.onJoinGroup(code);
                }
                dismiss();
            }
        });

        return view;
    }
}
