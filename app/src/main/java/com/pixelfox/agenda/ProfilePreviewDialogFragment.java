package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;

public class ProfilePreviewDialogFragment extends BottomSheetDialogFragment {

    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String USERNAME_KEY = "username";
    private static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";
    private static final String PHOTO_URL_KEY = "photoUrl";

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            View bottomSheetInternal = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheetInternal != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheetInternal);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_profile_preview, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ShapeableImageView ivPreview = view.findViewById(R.id.preview_iv_user);
        TextView tvName = view.findViewById(R.id.preview_tv_name);
        TextView tvId = view.findViewById(R.id.preview_tv_id);
        View viewStatusDot = view.findViewById(R.id.preview_view_status_dot);
        TextView tvStatus = view.findViewById(R.id.preview_tv_status);
        MaterialButton btnClose = view.findViewById(R.id.preview_btn_close);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String username = prefs.getString(USERNAME_KEY, user.getDisplayName());
            String localImagePath = prefs.getString(PROFILE_IMAGE_URI_KEY, null);
            String photoUrl = prefs.getString(PHOTO_URL_KEY, null);

            tvName.setText(username);
            tvId.setText(StorageHelper.getUserIdentifier(user.getUid()));

            boolean online = isNetworkAvailable();
            if (tvStatus != null && viewStatusDot != null) {
                tvStatus.setText(online ? getString(R.string.status_online) : getString(R.string.status_offline_label));
                int color = online ? android.R.color.holo_green_light : android.R.color.darker_gray;
                viewStatusDot.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), color)));
                
                // Opcional: Atenuar el texto si está desconectado
                tvStatus.setAlpha(online ? 1.0f : 0.6f);
            }

            Object imageSource = R.drawable.ic_person;
            if (localImagePath != null && new File(localImagePath).exists()) {
                imageSource = new File(localImagePath);
            } else if (photoUrl != null && !photoUrl.isEmpty()) {
                imageSource = photoUrl;
            } else if (user.getPhotoUrl() != null) {
                imageSource = user.getPhotoUrl();
            }

            Glide.with(this)
                    .load(imageSource)
                    .override(512, 512)
                    .centerCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(ivPreview);
        }

        btnClose.setOnClickListener(v -> dismiss());
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return false;
        Network activeNetwork = connectivityManager.getActiveNetwork();
        if (activeNetwork == null) return false;
        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
