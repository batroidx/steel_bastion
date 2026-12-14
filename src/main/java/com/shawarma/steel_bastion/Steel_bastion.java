package com.shawarma.steel_bastion;

import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.dsl.FXGL;
import com.almasb.fxgl.entity.Entity;
import com.almasb.fxgl.entity.component.Component;
import com.almasb.fxgl.input.UserAction;
import com.almasb.fxgl.texture.Texture;
import com.almasb.fxgl.ui.MDIWindow;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

public class Steel_bastion extends GameApplication {

    private MDIWindow aboutWindow;
    private MDIWindow exitWindow;
    private MDIWindow rulesWindow;

    // Главное меню
    private VBox mainMenuBox;
    private Text copyrightText;

    // Игровой HUD
    private VBox gameHUD;
    private Text moneyText;
    private Text livesText;
    private Text waveText;
    private Button btnBackToMenu;

    // Консоль уведомлений
    private VBox notificationBox;
    private final List<Text> notificationLines = new ArrayList<>();
    private static final int MAX_NOTIFICATIONS = 6;

    // Окно улучшения башни + затемнение
    private MDIWindow towerWindow;
    private Pane towerWindowOverlay;
    private TowerComponent selectedTower;
    private Text towerInfoText;
    private Button towerUpgradeButton;
    private boolean isTowerWindowOpen = false;

    // Фоны
    private Texture menuBackground;
    private Texture gameBackground;
    private Texture endBackground;

    // Экран конца игры
    private MDIWindow endWindow;

    // Игровые константы
    private static final int TOWER_COST = 50;
    private static final int PATH_RADIUS = 35;
    private static final int MAX_WAVES = 7;
    private static final int TOWER_SIZE = 40;
    private static final int ENEMY_SIZE = 40;

    private boolean isGameRunning = false;
    private boolean gameEnded = false;
    private int currentWave = 0;
    private int enemiesToSpawn = 0;
    private int enemiesSpawnedInWave = 0;
    private double waveSpawnTimer = 0;
    private double waveDelayTimer = 0;
    private boolean waveInProgress = false;

    @Override
    protected void initSettings(GameSettings settings) {
        settings.setWidth(800);
        settings.setHeight(600);
        settings.setTitle("Steel Bastion");
        settings.setManualResizeEnabled(true);
    }

    @Override
    protected void initGame() {
        menuBackground = FXGL.texture("bg.png");
        menuBackground.fitWidthProperty().bind(FXGL.getGameScene().getViewport().widthProperty());
        menuBackground.fitHeightProperty().bind(FXGL.getGameScene().getViewport().heightProperty());

        FXGL.entityBuilder().view(menuBackground).zIndex(-4).buildAndAttach();

        gameBackground = FXGL.texture("game_bg.png");
        gameBackground.fitWidthProperty().bind(FXGL.getGameScene().getViewport().widthProperty());
        gameBackground.fitHeightProperty().bind(FXGL.getGameScene().getViewport().heightProperty());
        gameBackground.setVisible(false);

        FXGL.entityBuilder().view(gameBackground).zIndex(-3).buildAndAttach();

        endBackground = FXGL.texture("fail.png");
        endBackground.fitWidthProperty().bind(FXGL.getGameScene().getViewport().widthProperty());
        endBackground.fitHeightProperty().bind(FXGL.getGameScene().getViewport().heightProperty());
        endBackground.setVisible(false);

        FXGL.entityBuilder().view(endBackground).zIndex(-2).buildAndAttach();

        FXGL.getSettings().setGlobalMusicVolume(0.5);
        safeLoopBGM("bg_music.wav");
    }

    @Override
    protected void initInput() {
        // ЛКМ — постройка башни
        FXGL.getInput().addAction(new UserAction("Place Tower") {
            @Override
            protected void onActionBegin() {
                if (!isGameRunning || gameEnded) return;
                if (isTowerWindowOpen) return; // окно открыто — клики по полю игнорируем

                double x = FXGL.getInput().getMousePositionWorld().getX();
                double y = FXGL.getInput().getMousePositionWorld().getY();

                if (findTowerAt(x, y) != null) return;

                int money = FXGL.getGameWorld().getProperties().getInt("money");
                if (money < TOWER_COST) {
                    addNotification("Недостаточно денег! Нужно: " + TOWER_COST);
                    return;
                }

                if (isOnPath(x, y)) {
                    addNotification("Нельзя строить на дороге!");
                    return;
                }

                buildTower(x, y);
                FXGL.getGameWorld().getProperties().setValue("money", money - TOWER_COST);
                safePlay("place.wav");
                addNotification("Башня построена (-" + TOWER_COST + ")");
            }
        }, MouseButton.PRIMARY);

        // ПКМ — окно улучшения
        FXGL.getInput().addEventHandler(MouseEvent.MOUSE_CLICKED, evt -> {
            if (evt.getButton() != MouseButton.SECONDARY) return;
            if (!isGameRunning || gameEnded) return;
            if (isTowerWindowOpen) return;

            double x = FXGL.getInput().getMousePositionWorld().getX();
            double y = FXGL.getInput().getMousePositionWorld().getY();

            Entity towerEntity = findTowerAt(x, y);
            if (towerEntity != null) {
                openTowerWindow(towerEntity.getComponent(TowerComponent.class));
            } else {
                closeTowerWindow();
            }
            evt.consume();
        });
    }

    @Override
    protected void initUI() {
        var titleFont = FXGL.getAssetLoader().loadFont("arial.ttf").newFont(44);
        var btnFont = FXGL.getAssetLoader().loadFont("arial.ttf").newFont(26);
        var copyFont = FXGL.getAssetLoader().loadFont("arial.ttf").newFont(16);

        Text logoText = new Text("STEEL BASTION");
        logoText.setFont(titleFont);
        logoText.setFill(Color.WHITE);

        Button btnPlay = createTextMenuButton("Играть", btnFont);
        btnPlay.setOnAction(e -> openRulesModal(btnFont));

        Button btnAbout = createTextMenuButton("Об игре", btnFont);
        btnAbout.setOnAction(e -> openAboutModal(btnFont));

        Button btnExit = createTextMenuButton("Выход", btnFont);
        btnExit.setOnAction(e -> openExitModal(btnFont));

        mainMenuBox = new VBox(15, logoText, btnPlay, btnAbout, btnExit);
        mainMenuBox.setAlignment(Pos.CENTER_RIGHT);
        mainMenuBox.setPadding(new Insets(40));

        mainMenuBox.layoutXProperty().bind(
                FXGL.getGameScene().getViewport().widthProperty().subtract(mainMenuBox.widthProperty())
        );
        mainMenuBox.layoutYProperty().bind(
                FXGL.getGameScene().getViewport().heightProperty().subtract(mainMenuBox.heightProperty()).divide(2)
        );

        copyrightText = new Text("Not deepseek games © 2026");
        copyrightText.setFont(copyFont);
        copyrightText.setFill(Color.LIGHTGRAY);
        copyrightText.setLayoutX(20);
        copyrightText.layoutYProperty().bind(
                FXGL.getGameScene().getViewport().heightProperty().subtract(20)
        );

        FXGL.addUINode(mainMenuBox);
        FXGL.addUINode(copyrightText);

        initGameHUD(btnFont);
        initNotificationConsole();
    }

    private void initNotificationConsole() {
        notificationBox = new VBox(2);
        notificationBox.setAlignment(Pos.BOTTOM_LEFT);
        notificationBox.setPickOnBounds(false);

        notificationBox.layoutXProperty().bind(
                FXGL.getGameScene().getViewport().widthProperty().subtract(notificationBox.widthProperty()).subtract(20)
        );
        notificationBox.layoutYProperty().bind(
                FXGL.getGameScene().getViewport().heightProperty().subtract(notificationBox.heightProperty()).subtract(20)
        );

        FXGL.addUINode(notificationBox);
        notificationBox.setVisible(false);
    }

    private void initGameHUD(Font btnFont) {
        moneyText = new Text("Деньги: 100");
        moneyText.setFont(Font.font("Arial", 20));
        moneyText.setFill(Color.GOLD);

        livesText = new Text("Жизни: 20");
        livesText.setFont(Font.font("Arial", 20));
        livesText.setFill(Color.RED);

        waveText = new Text("Волна: 1/" + MAX_WAVES);
        waveText.setFont(Font.font("Arial", 20));
        waveText.setFill(Color.WHITE);

        gameHUD = new VBox(10, moneyText, livesText, waveText);
        gameHUD.setLayoutX(20);
        gameHUD.setLayoutY(20);

        btnBackToMenu = createModalButton("В меню", Font.font("Arial", 18), 120);
        btnBackToMenu.setOnAction(e -> returnToMenu());
        btnBackToMenu.setLayoutX(660);
        btnBackToMenu.setLayoutY(20);

        FXGL.addUINode(gameHUD);
        FXGL.addUINode(btnBackToMenu);

        gameHUD.setVisible(false);
        btnBackToMenu.setVisible(false);
    }

    // ==========================================
    // ПРЕДУПРЕЖДЕНИЕ ПЕРЕД ИГРОЙ
    // ==========================================

    private void openRulesModal(Font font) {
        if (rulesWindow != null && rulesWindow.getParent() != null) return;

        safePlay("msg.wav");

        Pane modalOverlay = createModalOverlay();
        rulesWindow = FXGL.getUIFactoryService().newWindow();
        rulesWindow.setTitle("Правила и управление");
        rulesWindow.setPrefSize(520, 340);

        Text title = new Text("Внимание! Перед началом игры");
        title.setFont(Font.font("Arial", 20));
        title.setFill(Color.WHITE);

        Text rules = new Text(
                "Правыла:\n" +
                "- Злые мячи идут, не надо чтобы ломали твои никчемные 20 жизней\n" +
                "- Будет 7 волн\n\n" +
                "Упралвен:\n" +
                "- ЛКМ це поставить андрея\n" +
                "- ПКМ по андрею це улучшить андрея\n" +
                "- Конпка \"В меню\" хз что делае"
        );
        rules.setFont(Font.font("Arial", 15));
        rules.setFill(Color.WHITE);
        rules.setWrappingWidth(460);

        Button btnCancel = createModalButton("ОТМЕНА", Font.font("Arial", 18), 160);
        btnCancel.setOnAction(e -> {
            if (rulesWindow != null && rulesWindow.getParent() != null) FXGL.removeUINode(rulesWindow);
            if (modalOverlay.getParent() != null) FXGL.removeUINode(modalOverlay);
        });

        Button btnStart = createModalButton("ИГРАТЬ!!11!", Font.font("Arial", 18), 200);
        btnStart.setOnAction(e -> {
            if (rulesWindow != null && rulesWindow.getParent() != null) FXGL.removeUINode(rulesWindow);
            if (modalOverlay.getParent() != null) FXGL.removeUINode(modalOverlay);
            startGame();
        });

        HBox buttons = new HBox(20, btnCancel, btnStart);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(15, title, rules, buttons);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(20));
        rulesWindow.setContentPane(content);

        rulesWindow.parentProperty().addListener((obs, oldParent, newParent) -> {
            if (newParent == null) Platform.runLater(() -> {
                if (modalOverlay.getParent() != null) FXGL.removeUINode(modalOverlay);
            });
        });

        double centerX = (FXGL.getGameScene().getViewport().getWidth() - 520) / 2.0;
        double centerY = (FXGL.getGameScene().getViewport().getHeight() - 340) / 2.0;

        FXGL.addUINode(modalOverlay);
        FXGL.addUINode(rulesWindow, centerX, centerY);
    }

    // ==========================================
    // ЗАПУСК / ОСТАНОВКА ИГРЫ
    // ==========================================

    private void startGame() {
        isGameRunning = true;
        gameEnded = false;
        currentWave = 0;
        waveInProgress = false;
        waveDelayTimer = 1.0;
        enemiesToSpawn = 0;
        enemiesSpawnedInWave = 0;
        waveSpawnTimer = 0;

        mainMenuBox.setVisible(false);
        copyrightText.setVisible(false);

        gameBackground.setVisible(true);
        endBackground.setVisible(false);

        FXGL.getAudioPlayer().stopAllMusic();
        safeLoopBGM("game_music.wav");

        gameHUD.setVisible(true);
        btnBackToMenu.setVisible(true);
        notificationBox.setVisible(true);
        clearNotifications();

        FXGL.getGameWorld().getProperties().setValue("money", 120);
        FXGL.getGameWorld().getProperties().setValue("lives", 20);
        FXGL.getGameWorld().getProperties().setValue("wave", 1);

        moneyText.textProperty().bind(FXGL.getGameWorld().getProperties().intProperty("money").asString("Деньги: %d"));
        livesText.textProperty().bind(FXGL.getGameWorld().getProperties().intProperty("lives").asString("Жизни: %d"));
        waveText.textProperty().bind(FXGL.getGameWorld().getProperties().intProperty("wave").asString("Волна: %d/" + MAX_WAVES));

        drawPath();

        FXGL.getGameTimer().runAtInterval(() -> {
            if (isGameRunning && !gameEnded) {
                updateWaves(1.0 / 60.0);
            }
        }, Duration.seconds(1.0 / 60.0));

        addNotification("Игра началась! Волна 1 из " + MAX_WAVES);
        addNotification("ЛКМ — поставить башню (" + TOWER_COST + "), ПКМ — улучшить башню");
    }

    private void returnToMenu() {
        isGameRunning = false;
        gameEnded = false;
        closeTowerWindow();
        closeEndScreen();

        removeGameEntities();

        gameBackground.setVisible(false);
        endBackground.setVisible(false);

        gameHUD.setVisible(false);
        btnBackToMenu.setVisible(false);
        notificationBox.setVisible(false);

        mainMenuBox.setVisible(true);
        copyrightText.setVisible(true);

        FXGL.getAudioPlayer().stopAllMusic();
        safeLoopBGM("bg_music.wav");
    }

    private void restartGame() {
        closeEndScreen();
        isGameRunning = false;
        gameEnded = false;

        removeGameEntities();

        startGame();
    }

    private void removeGameEntities() {
        FXGL.getGameWorld().getEntitiesCopy().forEach(e -> {
            if (e.getViewComponent() != null && e.getZIndex() >= 0) {
                e.removeFromWorld();
            }
        });
    }

    // ==========================================
    // ВОЛНЫ
    // ==========================================

    private void updateWaves(double dt) {
        if (!isGameRunning || gameEnded) return;

        if (!waveInProgress) {
            waveDelayTimer -= dt;
            if (waveDelayTimer <= 0) {
                if (currentWave >= MAX_WAVES) {
                    winGame();
                    return;
                }
                startNextWave();
            }
            return;
        }

        if (enemiesSpawnedInWave < enemiesToSpawn) {
            waveSpawnTimer -= dt;
            if (waveSpawnTimer <= 0) {
                spawnEnemy(currentWave);
                enemiesSpawnedInWave++;
                waveSpawnTimer = getSpawnInterval(currentWave);
            }
        } else {
            long alive = FXGL.getGameWorld().getEntities().stream()
                    .filter(e -> e.hasComponent(EnemyComponent.class))
                    .count();
            if (alive == 0) {
                waveInProgress = false;
                waveDelayTimer = 3.0;
                if (currentWave >= MAX_WAVES) {
                    winGame();
                } else {
                    addNotification("Волна " + currentWave + " отбита!");
                }
            }
        }
    }

    private int getEnemiesForWave(int wave) {
        return 4 + wave * 2;
    }

    private double getSpawnInterval(int wave) {
        return Math.max(0.55, 0.95 - wave * 0.05);
    }

    private double getEnemySpeed(int wave) {
        return 100 + wave * 12;
    }

    private int getEnemyHealth(int wave) {
        return 3 + (wave - 1);
    }

    private void startNextWave() {
        currentWave++;
        waveInProgress = true;
        enemiesSpawnedInWave = 0;
        waveSpawnTimer = 0;

        enemiesToSpawn = getEnemiesForWave(currentWave);
        FXGL.getGameWorld().getProperties().setValue("wave", currentWave);

        addNotification("Волна " + currentWave + " началась! Врагов: " + enemiesToSpawn
                + ", скорость: " + (int) getEnemySpeed(currentWave));
    }

    // ==========================================
    // ЭКРАН КОНЦА ИГРЫ
    // ==========================================

    private void failGame() {
        if (gameEnded) return;
        gameEnded = true;
        isGameRunning = false;
        closeTowerWindow();

        showEndScreen(
                "fail.png",
                "fail.wav",
                "Вы ПРОИГРАЛИ!",
                "Мы проиграли битву, но не войну. Силы баскетбольных мячиков зачем то разрушили андрея, очень грстн (. Давайте отомстим этим! Дуракам!"
        );
    }

    private void winGame() {
        if (gameEnded) return;
        gameEnded = true;
        isGameRunning = false;
        closeTowerWindow();

        showEndScreen(
                "win.png",
                "win.wav",
                "Вы ПОБЕДИЛИ!",
                "Мы смогли! Смогли! Вот наши молодцы! Красавчики просто! Как так можно! Молодцы! Вот это я понимаю молодцы! Короче, мы выиграли, все цветет, в общем на фоне видно как все круто. Уро1"
        );
    }

    private void showEndScreen(String bgTexture, String music, String title, String body) {
        removeGameEntities();

        endBackground.setImage(FXGL.image(bgTexture));
        endBackground.setVisible(true);
        gameBackground.setVisible(false);

        FXGL.getAudioPlayer().stopAllMusic();
        safeLoopBGM(music);

        gameHUD.setVisible(false);
        btnBackToMenu.setVisible(false);
        notificationBox.setVisible(false);

        endWindow = FXGL.getUIFactoryService().newWindow();
        endWindow.setTitle(title);
        endWindow.setPrefSize(520, 320);

        Text titleText = new Text(title);
        titleText.setFont(Font.font("Arial", 26));
        titleText.setFill(Color.WHITE);

        Text bodyText = new Text(body);
        bodyText.setFont(Font.font("Arial", 16));
        bodyText.setFill(Color.WHITE);
        bodyText.setWrappingWidth(470);

        Button btnRestart = createModalButton("ЗАНОВО", Font.font("Arial", 18), 180);
        btnRestart.setOnAction(e -> restartGame());

        Button btnExit = createModalButton("ВЫХОД", Font.font("Arial", 18), 180);
        btnExit.setOnAction(e -> returnToMenu());

        HBox buttons = new HBox(20, btnRestart, btnExit);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(20, titleText, bodyText, buttons);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(20));
        endWindow.setContentPane(content);

        double centerX = (FXGL.getGameScene().getViewport().getWidth() - 520) / 2.0;
        double centerY = (FXGL.getGameScene().getViewport().getHeight() - 320) / 2.0;
        FXGL.addUINode(endWindow, centerX, centerY);
    }

    private void closeEndScreen() {
        if (endWindow != null && endWindow.getParent() != null) {
            FXGL.removeUINode(endWindow);
        }
        endWindow = null;
    }

    // ==========================================
    // КОНСОЛЬ УВЕДОМЛЕНИЙ
    // ==========================================

    private void addNotification(String message) {
        Text line = new Text(message);
        line.setFont(Font.font("Consolas", 14));
        line.setFill(Color.LIGHTGREEN);

        notificationLines.add(line);
        notificationBox.getChildren().add(line);

        while (notificationLines.size() > MAX_NOTIFICATIONS) {
            Text old = notificationLines.remove(0);
            notificationBox.getChildren().remove(old);
        }
    }

    private void clearNotifications() {
        notificationLines.clear();
        notificationBox.getChildren().clear();
    }

    // ==========================================
    // ПУТЬ
    // ==========================================

    private void drawPath() {
        List<Point2D> path = getEnemyPath();
        for (int i = 0; i < path.size() - 1; i++) {
            Point2D p1 = path.get(i);
            Point2D p2 = path.get(i + 1);
            Line line = new Line(p1.getX(), p1.getY(), p2.getX(), p2.getY());
            line.setStroke(Color.rgb(100, 100, 100, 0.5));
            line.setStrokeWidth(PATH_RADIUS * 2);
            FXGL.entityBuilder().view(line).zIndex(0).buildAndAttach();
        }
    }

    private List<Point2D> getEnemyPath() {
        List<Point2D> path = new ArrayList<>();
        path.add(new Point2D(0, 300));
        path.add(new Point2D(200, 300));
        path.add(new Point2D(200, 150));
        path.add(new Point2D(600, 150));
        path.add(new Point2D(600, 450));
        path.add(new Point2D(800, 450));
        return path;
    }

    // ==========================================
    // БАШНИ
    // ==========================================

    private Entity findTowerAt(double x, double y) {
        return FXGL.getGameWorld().getEntities().stream()
                .filter(e -> e.hasComponent(TowerComponent.class))
                .filter(e -> e.getCenter().distance(x, y) <= TOWER_SIZE)
                .findFirst()
                .orElse(null);
    }

    private boolean isOnPath(double x, double y) {
        List<Point2D> path = getEnemyPath();
        for (int i = 0; i < path.size() - 1; i++) {
            Point2D p1 = path.get(i);
            Point2D p2 = path.get(i + 1);
            if (distanceToSegment(x, y, p1.getX(), p1.getY(), p2.getX(), p2.getY()) < PATH_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private double distanceToSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double l2 = (x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2);
        if (l2 == 0) return Math.hypot(px - x1, py - y1);
        double t = ((px - x1) * (x2 - x1) + (py - y1) * (y2 - y1)) / l2;
        t = Math.max(0, Math.min(1, t));
        return Math.hypot(px - (x1 + t * (x2 - x1)), py - (y1 + t * (y2 - y1)));
    }

    private void buildTower(double x, double y) {
        Node view;
        try {
            Texture tex = FXGL.texture("tower.png", TOWER_SIZE, TOWER_SIZE);
            view = tex;
        } catch (Exception ex) {
            Rectangle rect = new Rectangle(TOWER_SIZE, TOWER_SIZE, Color.STEELBLUE);
            rect.setArcWidth(10);
            rect.setArcHeight(10);
            view = rect;
        }

        FXGL.entityBuilder()
                .at(x - TOWER_SIZE / 2.0, y - TOWER_SIZE / 2.0)
                .view(view)
                .with(new TowerComponent())
                .zIndex(5)
                .buildAndAttach();
    }

    // ==========================================
    // ОКНО УЛУЧШЕНИЯ БАШНИ (С ЗАТЕМНЕНИЕМ)
    // ==========================================

    private void openTowerWindow(TowerComponent tower) {
        closeTowerWindow();
        selectedTower = tower;
        isTowerWindowOpen = true;

        // Затемняющий оверлей, перехватывает клики
        towerWindowOverlay = createModalOverlay();
        towerWindowOverlay.setPickOnBounds(true);
        FXGL.addUINode(towerWindowOverlay);

        towerWindow = FXGL.getUIFactoryService().newWindow();
        towerWindow.setTitle("Башня");
        towerWindow.setPrefSize(320, 240);

        towerInfoText = new Text();
        towerInfoText.setFont(Font.font("Arial", 16));
        towerInfoText.setFill(Color.WHITE);
        towerInfoText.setWrappingWidth(270);

        towerUpgradeButton = createModalButton("Улучшить", Font.font("Arial", 18), 200);
        towerUpgradeButton.setOnAction(e -> upgradeSelectedTower());

        Button btnClose = createModalButton("Закрыть", Font.font("Arial", 16), 120);
        btnClose.setOnAction(e -> closeTowerWindow());

        VBox content = new VBox(15, towerInfoText, towerUpgradeButton, btnClose);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(15));
        towerWindow.setContentPane(content);

        refreshTowerWindow();

        double centerX = (FXGL.getGameScene().getViewport().getWidth() - 320) / 2.0;
        double centerY = (FXGL.getGameScene().getViewport().getHeight() - 240) / 2.0;
        FXGL.addUINode(towerWindow, centerX, centerY);

        towerWindow.parentProperty().addListener((obs, oldParent, newParent) -> {
            if (newParent == null) Platform.runLater(() -> {
                towerWindow = null;
                towerInfoText = null;
                towerUpgradeButton = null;
                selectedTower = null;
                isTowerWindowOpen = false;
                if (towerWindowOverlay != null) {
                    if (towerWindowOverlay.getParent() != null) FXGL.removeUINode(towerWindowOverlay);
                    towerWindowOverlay = null;
                }
            });
        });
    }

    private void refreshTowerWindow() {
        if (selectedTower == null || towerInfoText == null) return;

        TowerComponent t = selectedTower;
        towerInfoText.setText(
                "Уровень: " + t.level + "\n" +
                "Урон: " + t.damage + "\n" +
                "Радиус: " + (int) t.range + "\n" +
                "Скорострельность: " + String.format("%.2f", t.fireRate) + " выстр/сек\n" +
                "Стоимость улучшения: " + t.getUpgradeCost()
        );

        int money = FXGL.getGameWorld().getProperties().getInt("money");
        boolean canUpgrade = money >= t.getUpgradeCost() && t.level < t.MAX_LEVEL;
        towerUpgradeButton.setDisable(!canUpgrade);
        towerUpgradeButton.setText(t.level < t.MAX_LEVEL ? "Улучшить (" + t.getUpgradeCost() + ")" : "Макс. уровень");
    }

    private void upgradeSelectedTower() {
        if (selectedTower == null) return;

        int cost = selectedTower.getUpgradeCost();
        int money = FXGL.getGameWorld().getProperties().getInt("money");

        if (selectedTower.level >= selectedTower.MAX_LEVEL) {
            addNotification("Башня уже максимального уровня!");
            return;
        }
        if (money < cost) {
            addNotification("Недостаточно денег для улучшения!");
            return;
        }

        FXGL.getGameWorld().getProperties().setValue("money", money - cost);
        selectedTower.upgrade();
        safePlay("up.wav");
        addNotification("Башня улучшена до уровня " + selectedTower.level + " (-" + cost + ")");
        refreshTowerWindow();
    }

    private void closeTowerWindow() {
        if (towerWindow != null && towerWindow.getParent() != null) {
            FXGL.removeUINode(towerWindow);
        }
        if (towerWindowOverlay != null) {
            if (towerWindowOverlay.getParent() != null) FXGL.removeUINode(towerWindowOverlay);
            towerWindowOverlay = null;
        }
        towerWindow = null;
        towerInfoText = null;
        towerUpgradeButton = null;
        selectedTower = null;
        isTowerWindowOpen = false;
    }

    // ==========================================
    // СПАВН ВРАГОВ / ЖИЗНИ / ДЕНЬГИ
    // ==========================================

    private void spawnEnemy(int wave) {
        Node view;
        try {
            Texture tex = FXGL.texture("enemy.png", ENEMY_SIZE, ENEMY_SIZE);
            view = tex;
        } catch (Exception ex) {
            view = new Circle(ENEMY_SIZE / 2.0, Color.CRIMSON);
        }

        FXGL.entityBuilder()
                .at(0, 300 - ENEMY_SIZE / 2.0)
                .view(view)
                .with(new EnemyComponent(getEnemyPath(), getEnemyHealth(wave), getEnemySpeed(wave)))
                .zIndex(6)
                .buildAndAttach();
    }

    private void loseLife() {
        int lives = FXGL.getGameWorld().getProperties().getInt("lives");
        FXGL.getGameWorld().getProperties().setValue("lives", lives - 1);
        addNotification("Враг прорвался! Жизней осталось: " + (lives - 1));

        if (lives - 1 <= 0) {
            failGame();
        }
    }

    private void addMoney(int amount) {
        int money = FXGL.getGameWorld().getProperties().getInt("money");
        FXGL.getGameWorld().getProperties().setValue("money", money + amount);
    }

    // ==========================================
    // КОМПОНЕНТЫ
    // ==========================================

    class EnemyComponent extends Component {
        private final List<Point2D> path;
        private int currentWaypoint = 0;
        private final double speed;
        private int health;
        private final int reward = 15;

        public EnemyComponent(List<Point2D> path, int health, double speed) {
            this.path = path;
            this.health = health;
            this.speed = speed;
        }

        @Override
        public void onUpdate(double tpf) {
            if (currentWaypoint >= path.size()) {
                entity.removeFromWorld();
                loseLife();
                return;
            }

            Point2D target = path.get(currentWaypoint);
            double dx = target.getX() - entity.getX();
            double dy = target.getY() - entity.getY();
            double dist = Math.hypot(dx, dy);

            if (dist < speed * tpf) {
                entity.setPosition(target);
                currentWaypoint++;
            } else {
                entity.translateX((dx / dist) * speed * tpf);
                entity.translateY((dy / dist) * speed * tpf);
            }
        }

        public void takeDamage(int amount) {
            health -= amount;
            if (health <= 0) {
                entity.removeFromWorld();
                addMoney(reward);
                safePlay("kill.wav");
            }
        }
    }

    class TowerComponent extends Component {
        public final int MAX_LEVEL = 5;
        public int level = 1;
        public double range = 150;
        public double fireRate = 1.0;
        public int damage = 1;

        private double timer = 0;

        public int getUpgradeCost() {
            return 40 + (level - 1) * 30;
        }

        public void upgrade() {
            if (level >= MAX_LEVEL) return;
            level++;
            damage += 1;
            range += 25;
            fireRate += 0.25;
        }

        @Override
        public void onUpdate(double tpf) {
            timer += tpf;
            double interval = 1.0 / fireRate;
            if (timer >= interval) {
                Entity target = findTarget();
                if (target != null) {
                    shoot(target);
                    timer = 0;
                }
            }
        }

        private Entity findTarget() {
            return FXGL.getGameWorld().getEntities().stream()
                    .filter(e -> e.hasComponent(EnemyComponent.class))
                    .filter(e -> entity.getCenter().distance(e.getCenter()) <= range)
                    .findFirst()
                    .orElse(null);
        }

        private void shoot(Entity target) {
            Circle view = new Circle(5, Color.YELLOW);
            FXGL.entityBuilder()
                    .at(entity.getCenter().getX(), entity.getCenter().getY())
                    .view(view)
                    .with(new ProjectileComponent(target, damage))
                    .zIndex(7)
                    .buildAndAttach();
            safePlay("shoot.wav");
        }
    }

    class ProjectileComponent extends Component {
        private final Entity target;
        private final double speed = 400;
        private final int damage;

        public ProjectileComponent(Entity target, int damage) {
            this.target = target;
            this.damage = damage;
        }

        @Override
        public void onUpdate(double tpf) {
            if (target == null || !target.isActive()) {
                entity.removeFromWorld();
                return;
            }

            double dx = target.getCenter().getX() - entity.getCenter().getX();
            double dy = target.getCenter().getY() - entity.getCenter().getY();
            double dist = Math.hypot(dx, dy);

            if (dist < 15) {
                target.getComponent(EnemyComponent.class).takeDamage(damage);
                entity.removeFromWorld();
            } else {
                entity.translateX((dx / dist) * speed * tpf);
                entity.translateY((dy / dist) * speed * tpf);
            }
        }
    }

    // ==========================================
    // ЗВУК (безопасные обёртки)
    // ==========================================

    private void safePlay(String sound) {
        try {
            FXGL.play(sound);
        } catch (Exception ex) {
            // файл отсутствует или битый — не роняем игру
        }
    }

    private void safeLoopBGM(String music) {
        try {
            FXGL.loopBGM(music);
        } catch (Exception ex) {
            // например, win.wav не 16-bit PCM — игра продолжает работать без музыки
            System.err.println("Не удалось воспроизвести музыку: " + music + " (" + ex.getMessage() + ")");
        }
    }

    // ==========================================
    // UI-ХЕЛПЕРЫ
    // ==========================================

    private Button createTextMenuButton(String text, Font font) {
        Button btn = new Button(text);
        btn.setFont(font);
        btn.setPadding(Insets.EMPTY);

        String defaultStyle = "-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: white;";
        String hoverStyle = "-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #87CEFA;";

        btn.setStyle(defaultStyle);
        btn.setOnMouseEntered(e -> btn.setStyle(hoverStyle));
        btn.setOnMouseExited(e -> btn.setStyle(defaultStyle));

        return btn;
    }

    private Button createModalButton(String text, Font font, double width) {
        Button btn = new Button(text);
        btn.setFont(font);
        btn.setPrefWidth(width);
        btn.setStyle("-fx-background-color: rgba(20, 25, 35, 0.85); -fx-text-fill: white; -fx-border-color: #4682B4; -fx-border-width: 2;");
        return btn;
    }

    private void openAboutModal(Font font) {
        if (aboutWindow != null && aboutWindow.getParent() != null) return;

        safePlay("msg.wav");

        Pane modalOverlay = createModalOverlay();
        aboutWindow = FXGL.getUIFactoryService().newWindow();
        aboutWindow.setTitle("Об игре");
        aboutWindow.setPrefSize(460, 220);

        Text desc = new Text("Наша корпорация not deepseek games сделала невероятно интересную игру! Ставьте башни кликом мыши, не дайте врагам пройти по пути. ПКМ по башне — улучшение.");
        desc.setFont(Font.font(font.getFamily(), 18));
        desc.setFill(Color.WHITE);
        desc.setWrappingWidth(410);

        VBox content = new VBox(desc);
        content.setPadding(new Insets(20));
        aboutWindow.setContentPane(content);

        aboutWindow.parentProperty().addListener((obs, oldParent, newParent) -> {
            if (newParent == null) Platform.runLater(() -> {
                if (modalOverlay.getParent() != null) FXGL.removeUINode(modalOverlay);
            });
        });

        double centerX = (FXGL.getGameScene().getViewport().getWidth() - 460) / 2.0;
        double centerY = (FXGL.getGameScene().getViewport().getHeight() - 220) / 2.0;

        FXGL.addUINode(modalOverlay);
        FXGL.addUINode(aboutWindow, centerX, centerY);
    }

    private void openExitModal(Font font) {
        if (exitWindow != null && exitWindow.getParent() != null) return;

        safePlay("msg.wav");

        Pane modalOverlay = createModalOverlay();
        exitWindow = FXGL.getUIFactoryService().newWindow();
        exitWindow.setTitle("Выход из игры");
        exitWindow.setPrefSize(380, 180);

        Text question = new Text("Вы действительно хотите выйти?");
        question.setFont(Font.font(font.getFamily(), 18));
        question.setFill(Color.WHITE);

        Button btnYes = createModalButton("Выйти", Font.font(font.getFamily(), 18), 130);
        btnYes.setOnAction(e -> FXGL.getGameController().exit());

        Button btnNo = createModalButton("Нет", Font.font(font.getFamily(), 18), 130);
        btnNo.setOnAction(e -> {
            if (exitWindow != null && exitWindow.getParent() != null) FXGL.removeUINode(exitWindow);
        });

        HBox buttons = new HBox(20, btnYes, btnNo);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(25, question, buttons);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(20));
        exitWindow.setContentPane(content);

        exitWindow.parentProperty().addListener((obs, oldParent, newParent) -> {
            if (newParent == null) Platform.runLater(() -> {
                if (modalOverlay.getParent() != null) FXGL.removeUINode(modalOverlay);
            });
        });

        double centerX = (FXGL.getGameScene().getViewport().getWidth() - 380) / 2.0;
        double centerY = (FXGL.getGameScene().getViewport().getHeight() - 180) / 2.0;

        FXGL.addUINode(modalOverlay);
        FXGL.addUINode(exitWindow, centerX, centerY);
    }

    private Pane createModalOverlay() {
        Pane overlay = new Pane();
        overlay.prefWidthProperty().bind(FXGL.getGameScene().getViewport().widthProperty());
        overlay.prefHeightProperty().bind(FXGL.getGameScene().getViewport().heightProperty());
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.6);");
        return overlay;
    }

    public static void main(String[] args) {
        launch(args);
    }
}