package com.pixelfox.agenda;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class SnakeGameView extends View {

    private Paint paint = new Paint();
    private Paint gridPaint = new Paint();
    private List<Point> snake = new ArrayList<>();
    private Point food;
    private int score = 0;
    private Direction direction = Direction.RIGHT;
    private boolean gameOver = false;

    // Aumentado el tamaño del punto de 40 a 80
    private static final int DOT_SIZE = 80;
    private static final int DELAY = 150;

    private OnScoreChangedListener scoreChangedListener;
    private OnGameOverListener gameOverListener;

    public interface OnScoreChangedListener {
        void onScoreChanged(int score);
    }

    public interface OnGameOverListener {
        void onGameOver();
    }

    public void setOnScoreChangedListener(OnScoreChangedListener listener) {
        this.scoreChangedListener = listener;
    }

    public void setOnGameOverListener(OnGameOverListener listener) {
        this.gameOverListener = listener;
    }

    private enum Direction {
        UP, DOWN, LEFT, RIGHT
    }

    public SnakeGameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        gridPaint.setColor(Color.LTGRAY);
        initGame();
    }

    private void initGame() {
        snake.clear();
        snake.add(new Point(5, 5));
        snake.add(new Point(4, 5));
        snake.add(new Point(3, 5));

        score = 0;
        direction = Direction.RIGHT;
        gameOver = false;

        if (scoreChangedListener != null) {
            scoreChangedListener.onScoreChanged(score);
        }

        startGameLoop();
    }

    public void restartGame() {
        initGame();
        spawnFood();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        spawnFood();
    }

    private void startGameLoop() {
        postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!gameOver) {
                    updateGame();
                    invalidate(); // Redraw the view
                    postDelayed(this, DELAY);
                }
            }
        }, DELAY);
    }

    private void updateGame() {
        moveSnake();
        checkFoodCollision();
        checkWallCollision();
        checkSelfCollision();
    }

    private void moveSnake() {
        Point head = snake.get(0);
        Point newHead = new Point(head.getX(), head.getY());

        switch (direction) {
            case UP:
                newHead.setY(newHead.getY() - 1);
                break;
            case DOWN:
                newHead.setY(newHead.getY() + 1);
                break;
            case LEFT:
                newHead.setX(newHead.getX() - 1);
                break;
            case RIGHT:
                newHead.setX(newHead.getX() + 1);
                break;
        }

        snake.add(0, newHead);
        if (snake.size() > score + 3) {
            snake.remove(snake.size() - 1);
        }
    }

    private void checkFoodCollision() {
        Point head = snake.get(0);
        if (food != null && head.getX() == food.getX() && head.getY() == food.getY()) {
            score++;
            if (scoreChangedListener != null) {
                scoreChangedListener.onScoreChanged(score);
            }
            spawnFood();
        }
    }

    private void setGameOver() {
        gameOver = true;
        if (gameOverListener != null) {
            gameOverListener.onGameOver();
        }
    }

    private void checkWallCollision() {
        Point head = snake.get(0);
        int widthInDots = getWidth() / DOT_SIZE;
        int heightInDots = getHeight() / DOT_SIZE;

        if (widthInDots == 0 || heightInDots == 0) return;

        if (head.getX() < 0 || head.getX() >= widthInDots || head.getY() < 0 || head.getY() >= heightInDots) {
            setGameOver();
        }
    }

    private void checkSelfCollision() {
        Point head = snake.get(0);
        for (int i = 1; i < snake.size(); i++) {
            if (head.getX() == snake.get(i).getX() && head.getY() == snake.get(i).getY()) {
                setGameOver();
                break;
            }
        }
    }

    private void spawnFood() {
        Random random = new Random();
        int widthInDots = getWidth() / DOT_SIZE;
        int heightInDots = getHeight() / DOT_SIZE;

        if (widthInDots > 0 && heightInDots > 0) {
            boolean valid;
            Point newFood;
            do {
                valid = true;
                newFood = new Point(random.nextInt(widthInDots), random.nextInt(heightInDots));
                for (Point p : snake) {
                    if (p.getX() == newFood.getX() && p.getY() == newFood.getY()) {
                        valid = false;
                        break;
                    }
                }
            } while (!valid);
            food = newFood;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int widthInDots = getWidth() / DOT_SIZE;
        int heightInDots = getHeight() / DOT_SIZE;

        // Draw grid
        for (int i = 0; i < widthInDots; i++) {
            canvas.drawLine(i * DOT_SIZE, 0, i * DOT_SIZE, getHeight(), gridPaint);
        }
        for (int i = 0; i < heightInDots; i++) {
            canvas.drawLine(0, i * DOT_SIZE, getWidth(), i * DOT_SIZE, gridPaint);
        }

        if (gameOver) {
            paint.setColor(Color.RED);
            paint.setTextSize(60);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(getContext().getString(R.string.game_over_label), getWidth() / 2f, getHeight() / 2f, paint);
            return;
        }

        if (food == null) {
            return;
        }

        // Draw food
        paint.setColor(Color.MAGENTA);
        canvas.drawRect(food.getX() * DOT_SIZE, food.getY() * DOT_SIZE, (food.getX() + 1) * DOT_SIZE, (food.getY() + 1) * DOT_SIZE, paint);

        // Draw snake
        paint.setColor(Color.CYAN);
        for (Point p : snake) {
            canvas.drawRect(p.getX() * DOT_SIZE, p.getY() * DOT_SIZE, (p.getX() + 1) * DOT_SIZE, (p.getY() + 1) * DOT_SIZE, paint);
        }
    }

    private float lastX, lastY;

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (gameOver) {
            return false;
        }

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                break;
            case MotionEvent.ACTION_UP:
                float deltaX = event.getX() - lastX;
                float deltaY = event.getY() - lastY;

                if (Math.abs(deltaX) > Math.abs(deltaY)) { // Horizontal swipe
                    if (deltaX > 0 && direction != Direction.LEFT) {
                        direction = Direction.RIGHT;
                    } else if (deltaX < 0 && direction != Direction.RIGHT) {
                        direction = Direction.LEFT;
                    }
                } else { // Vertical swipe
                    if (deltaY > 0 && direction != Direction.UP) {
                        direction = Direction.DOWN;
                    } else if (deltaY < 0 && direction != Direction.DOWN) {
                        direction = Direction.UP;
                    }
                }
                break;
        }
        return true;
    }
    public int getScore() {
        return score;
    }

}
