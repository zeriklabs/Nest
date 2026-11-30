package com.pixelfox.agenda;

import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

public class SnakeGameDialog extends DialogFragment {

    private SnakeGameView snakeGameView;
    private TextView tvScore;
    private Button btnTryAgain;
    private long lastBackPressTime = 0;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Evita que se cierre al tocar fuera o pulsar atrás accidentalmente
        setCancelable(false);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_snake_game, container, false);

        snakeGameView = view.findViewById(R.id.snakeGameView);
        tvScore = view.findViewById(R.id.tvScore);
        btnTryAgain = view.findViewById(R.id.btnTryAgain);

        snakeGameView.setOnScoreChangedListener(score -> {
            tvScore.setText(getString(R.string.score_format, score));
        });

        snakeGameView.setOnGameOverListener(() -> {
            btnTryAgain.setVisibility(View.VISIBLE);
        });

        btnTryAgain.setOnClickListener(v -> {
            btnTryAgain.setVisibility(View.GONE);
            snakeGameView.restartGame();
        });

        // Manejar la tecla atrás para requerir doble pulsación
        view.setFocusableInTouchMode(true);
        view.requestFocus();
        view.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                long currentTime = System.currentTimeMillis();
                if (currentTime - lastBackPressTime < 2000) {
                    dismiss();
                } else {
                    lastBackPressTime = currentTime;
                    Toast.makeText(getContext(), R.string.msg_back_to_exit, Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            return false;
        });

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            int width = (int) (metrics.widthPixels * 0.90);
            int height = (int) (metrics.heightPixels * 0.80);
            getDialog().getWindow().setLayout(width, height);
            getDialog().getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }
}
