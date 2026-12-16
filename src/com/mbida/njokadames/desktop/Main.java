package com.mbida.njokadames.desktop;

import com.mbida.njokadames.engine.GameEngine;
import com.mbida.njokadames.engine.GameEngine.Move;
import com.mbida.njokadames.ai.DraughtsAI;
import com.mbida.njokadames.desktop.ui.Theme;
import com.mbida.njokadames.desktop.ui.BoardPanel;
import com.mbida.njokadames.desktop.ui.PremiumButton;
import com.mbida.njokadames.desktop.ui.PremiumPanel;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Main extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
    private static final long MAX_SAVE_FILE_SIZE = 64L * 1024L;

    private static final class GameSnapshot {
        final int[][] board;
        final int player;

        GameSnapshot(int[][] board, int player) {
            this.board = board;
            this.player = player;
        }
    }

    private final List<GameSnapshot> history = new ArrayList<>();
    private int historyIndex = -1;
    private PremiumButton undoButton;
    private PremiumButton redoButton;

    private GameEngine game = new GameEngine();

    private final DraughtsAI ai = new DraughtsAI();

    private final BoardPanel boardPanel;
    private JPanel sidebarPanel;
    private javax.swing.JScrollPane sidebarScroll;
    private PremiumButton sidebarToggle;
    private PremiumButton pauseButton;

    private boolean paused = false;

    private final JLabel status = new JLabel("À vous de jouer — Blancs");
    private final JLabel pieces = new JLabel();
    private final JLabel turnIndicator = new JLabel("BLANCS");

    private final JComboBox<String> mode = new JComboBox<>(
            new String[]{"Deux joueurs", "Contre l'IA"}
    );

    private final JComboBox<String> difficulty = new JComboBox<>(
            new String[]{
                "Facile", "Moyen", "Difficile", "Expert", "Maître"
            }
    );

    private List<Move> candidates = new ArrayList<>();

    private int selectedSquare = -1;
    private int pathIndex = 1;
    private boolean aiThinking = false;
    private boolean moveAnimating = false;

    public Main() {
        super("NJOKA DAMES — Édition Premium");

        boardPanel = new BoardPanel(this::handleSquare);
        saveSnapshot();

        configureWindow();
        buildInterface();
        updateInformation();
        refreshBoard();

        setLocationRelativeTo(null);
        setVisible(true);
    }

    private void configureWindow() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        java.net.URL applicationIcon = Main.class.getResource(
                "/icons/NJOKA_DAMES_logo_300x300.png"
        );

        if (applicationIcon != null) {
            setIconImage(new ImageIcon(applicationIcon).getImage());
        } else {
            LOGGER.warning(
                    "Icône NJOKA-DAMES introuvable dans les ressources."
            );
        }

        setMinimumSize(new Dimension(850, 680));
        setSize(1180, 880);

        getContentPane().setBackground(Theme.BACKGROUND);
        setLayout(new BorderLayout(14, 14));
    }

    private void buildInterface() {
        add(buildHeader(), BorderLayout.NORTH);
        add(buildMainContent(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);
    }

    private JPanel buildHeader() {
        PremiumPanel header = new PremiumPanel(true);
        header.setLayout(new BorderLayout(15, 5));
        header.setBorder(new EmptyBorder(12, 22, 12, 22));

        JPanel identity = new JPanel();
        identity.setOpaque(false);
        identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("NJOKA DAMES");
        title.setFont(new Font("SansSerif", Font.BOLD, 30));
        title.setForeground(Theme.GOLD_LIGHT);

        JLabel subtitle = new JLabel(
                "DAMES INTERNATIONALES  •  PLATEAU 10 × 10"
        );
        subtitle.setFont(Theme.SMALL);
        subtitle.setForeground(Theme.MUTED);

        identity.add(title);
        identity.add(Box.createVerticalStrut(4));
        identity.add(subtitle);

        JLabel edition = new JLabel("ÉDITION PREMIUM");
        edition.setFont(Theme.BUTTON);
        edition.setForeground(Theme.GOLD);

        JPanel headerActions = new JPanel(
                new FlowLayout(FlowLayout.RIGHT, 12, 0)
        );
        headerActions.setOpaque(false);

        sidebarToggle = new PremiumButton("MASQUER LE MENU");
        sidebarToggle.setPreferredSize(new Dimension(170, 40));
        sidebarToggle.addActionListener(e -> toggleSidebar());

        headerActions.add(sidebarToggle);
        headerActions.add(edition);

        header.add(identity, BorderLayout.WEST);
        header.add(headerActions, BorderLayout.EAST);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(12, 16, 0, 16));
        wrapper.add(header, BorderLayout.CENTER);

        return wrapper;
    }

    private JPanel buildMainContent() {
        JPanel content = new JPanel(new BorderLayout(16, 0));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(0, 16, 0, 16));

        PremiumPanel boardCard = new PremiumPanel(true);
        boardCard.setLayout(new BorderLayout());
        boardCard.setBorder(new EmptyBorder(14, 14, 14, 14));

        boardCard.add(boardPanel, BorderLayout.CENTER);

        sidebarPanel = buildSidebar();

        sidebarScroll = new javax.swing.JScrollPane(sidebarPanel);
        sidebarScroll.setPreferredSize(new Dimension(275, 640));
        sidebarScroll.setMinimumSize(new Dimension(220, 300));
        sidebarScroll.setBorder(null);
        sidebarScroll.setOpaque(false);
        sidebarScroll.getViewport().setOpaque(false);
        sidebarScroll.setHorizontalScrollBarPolicy(
                javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
        );
        sidebarScroll.setVerticalScrollBarPolicy(
                javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
        );

        content.add(boardCard, BorderLayout.CENTER);
        content.add(sidebarScroll, BorderLayout.EAST);

        return content;
    }

    private void toggleSidebar() {
        if (sidebarScroll == null || sidebarToggle == null) {
            return;
        }

        boolean visible = !sidebarScroll.isVisible();
        sidebarScroll.setVisible(visible);
        sidebarToggle.setText(
                visible ? "MASQUER LE MENU" : "AFFICHER LE MENU"
        );

        revalidate();
        repaint();
    }

    private JPanel buildSidebar() {
        PremiumPanel sidebar = new PremiumPanel(false);
        sidebar.setPreferredSize(new Dimension(275, 640));
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBorder(new EmptyBorder(20, 18, 20, 18));

        JLabel section = makeLabel("CENTRE DE CONTRÔLE", Theme.GOLD);
        sidebar.add(section);
        sidebar.add(Box.createVerticalStrut(18));

        sidebar.add(makeLabel("TOUR DE JEU", Theme.MUTED));
        sidebar.add(Box.createVerticalStrut(7));

        turnIndicator.setFont(new Font("SansSerif", Font.BOLD, 23));
        turnIndicator.setForeground(Theme.GOLD_LIGHT);
        turnIndicator.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(turnIndicator);

        sidebar.add(Box.createVerticalStrut(18));
        sidebar.add(makeLabel("MODE DE JEU", Theme.MUTED));
        sidebar.add(Box.createVerticalStrut(7));

        styleCombo(mode);
        sidebar.add(mode);

        sidebar.add(Box.createVerticalStrut(15));
        sidebar.add(makeLabel("DIFFICULTÉ DE L'IA", Theme.MUTED));
        sidebar.add(Box.createVerticalStrut(7));

        styleCombo(difficulty);
        difficulty.setEnabled(false);
        sidebar.add(difficulty);

        sidebar.add(Box.createVerticalStrut(22));

        PremiumButton newGameButton =
                new PremiumButton("NOUVELLE PARTIE");

        newGameButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        newGameButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 48
        ));

        newGameButton.addActionListener(e -> newGame());
        sidebar.add(newGameButton);

        sidebar.add(Box.createVerticalStrut(10));

        PremiumButton saveButton =
                new PremiumButton("SAUVEGARDER LA PARTIE");
        saveButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        saveButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 44
        ));
        saveButton.addActionListener(e -> saveGame());
        sidebar.add(saveButton);

        sidebar.add(Box.createVerticalStrut(10));

        PremiumButton loadButton =
                new PremiumButton("CHARGER UNE PARTIE");
        loadButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        loadButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 44
        ));
        loadButton.addActionListener(e -> loadGame());
        sidebar.add(loadButton);

        sidebar.add(Box.createVerticalStrut(10));

        pauseButton = new PremiumButton("METTRE EN PAUSE");
        pauseButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        pauseButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 44
        ));
        pauseButton.addActionListener(e -> togglePause());
        sidebar.add(pauseButton);

        sidebar.add(Box.createVerticalStrut(10));

        undoButton = new PremiumButton("ANNULER LE COUP");
        undoButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        undoButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 44
        ));
        undoButton.addActionListener(e -> undoMove());
        sidebar.add(undoButton);

        sidebar.add(Box.createVerticalStrut(10));

        redoButton = new PremiumButton("RÉTABLIR LE COUP");
        redoButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        redoButton.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 44
        ));
        redoButton.addActionListener(e -> redoMove());
        sidebar.add(redoButton);

        sidebar.add(Box.createVerticalStrut(24));
        sidebar.add(makeLabel("STATISTIQUES", Theme.GOLD));
        sidebar.add(Box.createVerticalStrut(10));

        pieces.setFont(Theme.BODY);
        pieces.setForeground(Theme.TEXT);
        pieces.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(pieces);

        sidebar.add(Box.createVerticalStrut(20));

        PremiumPanel rules = new PremiumPanel(false);
        rules.setLayout(new BoxLayout(rules, BoxLayout.Y_AXIS));
        rules.setAlignmentX(Component.LEFT_ALIGNMENT);
        rules.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 150
        ));

        JLabel rulesTitle = makeLabel("RÈGLES", Theme.GOLD);
        JLabel rulesText = new JLabel(
                "<html><div style='width:190px'>"
                + "• Prises obligatoires<br>"
                + "• Prise du maximum de pièces<br>"
                + "• Dames volantes<br>"
                + "• Prises multiples"
                + "</div></html>"
        );

        rulesText.setForeground(Theme.MUTED);
        rulesText.setFont(Theme.SMALL);

        rules.add(rulesTitle);
        rules.add(Box.createVerticalStrut(9));
        rules.add(rulesText);

        sidebar.add(rules);

        sidebar.add(Box.createVerticalGlue());

        JLabel signature = makeLabel(
                "NJOKA  •  STRATÉGIE  •  EXCELLENCE",
                Theme.GOLD_DARK
        );
        signature.setFont(new Font("SansSerif", Font.BOLD, 9));
        sidebar.add(signature);

        mode.addActionListener(e -> {
            difficulty.setEnabled(mode.getSelectedIndex() == 1);
            newGame();
        });

        return sidebar;
    }

    private JPanel buildFooter() {
        PremiumPanel footer = new PremiumPanel(false);
        footer.setLayout(new BorderLayout(8, 5));
        footer.setBorder(new EmptyBorder(9, 18, 9, 18));

        status.setFont(Theme.BODY);
        status.setForeground(Theme.GOLD_LIGHT);

        JLabel help = new JLabel(
                "Sélectionnez une pièce puis sa destination."
        );
        help.setFont(Theme.SMALL);
        help.setForeground(Theme.MUTED);

        JPanel information = new JPanel(new BorderLayout(12, 0));
        information.setOpaque(false);
        information.add(status, BorderLayout.WEST);
        information.add(help, BorderLayout.EAST);

        JLabel copyright = new JLabel(
                "© Mbida Mbida Camille — Tous droits réservés.",
                JLabel.CENTER
        );
        copyright.setFont(new Font("SansSerif", Font.PLAIN, 10));
        copyright.setForeground(Theme.MUTED);

        footer.add(information, BorderLayout.CENTER);
        footer.add(copyright, BorderLayout.SOUTH);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(0, 16, 12, 16));
        wrapper.add(footer, BorderLayout.CENTER);

        return wrapper;
    }

    private JLabel makeLabel(String text, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(Theme.BUTTON);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private void styleCombo(JComboBox<String> combo) {
        combo.setFont(Theme.BODY);
        combo.setForeground(Theme.TEXT);
        combo.setBackground(Theme.SURFACE_LIGHT);
        combo.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 42
        ));
        combo.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    private void refreshBoard() {
        boolean locked = paused
                || aiThinking
                || moveAnimating
                || game.isGameOver()
                || (mode.getSelectedIndex() == 1
                && game.getCurrentPlayer() == GameEngine.BLACK);

        boardPanel.setGameState(
                game,
                selectedSquare,
                candidates,
                pathIndex,
                locked
        );

        boolean controlsAvailable = !aiThinking && !moveAnimating;

        if (mode != null) {
            mode.setEnabled(controlsAvailable);
        }

        if (difficulty != null) {
            difficulty.setEnabled(
                    controlsAvailable && mode.getSelectedIndex() == 1
            );
        }

        if (pauseButton != null) {
            pauseButton.setText(
                    paused ? "REPRENDRE LA PARTIE" : "METTRE EN PAUSE"
            );
            pauseButton.setEnabled(
                    controlsAvailable && !game.isGameOver()
            );
        }

        if (undoButton != null) {
            int undoSteps = getUndoStepCount();
            undoButton.setEnabled(
                    undoSteps > 0 && historyIndex >= undoSteps
                    && controlsAvailable
            );
        }

        if (redoButton != null) {
            int redoSteps = getRedoStepCount();
            redoButton.setEnabled(
                    redoSteps > 0
                    && historyIndex + redoSteps < history.size()
                    && controlsAvailable
            );
        }
    }

    private void saveSnapshot() {
        while (history.size() > historyIndex + 1) {
            history.remove(history.size() - 1);
        }

        history.add(new GameSnapshot(
                game.getBoard(),
                game.getCurrentPlayer()
        ));

        historyIndex = history.size() - 1;
    }

    private void restoreSnapshot(String message) {
        boardPanel.cancelMoveAnimation();
        moveAnimating = false;
        aiThinking = false;

        GameSnapshot snapshot = history.get(historyIndex);
        game = new GameEngine(snapshot.board, snapshot.player);

        candidates.clear();
        selectedSquare = -1;
        pathIndex = 1;
        paused = false;

        status.setText(
                message + " — "
                + (game.getCurrentPlayer() == GameEngine.WHITE
                ? "Au tour des Blancs."
                : "Au tour des Noirs.")
        );

        updateInformation();
        refreshBoard();

        if (game.isGameOver()) {
            showWinner();
        } else if (mode.getSelectedIndex() == 1
                && game.getCurrentPlayer() == GameEngine.BLACK) {
            startAI();
        }
    }

    private int getUndoStepCount() {
        if (historyIndex <= 0) {
            return 0;
        }

        if (mode.getSelectedIndex() != 1) {
            return 1;
        }

        GameSnapshot current = history.get(historyIndex);

        // Si les Blancs doivent rejouer, l'IA vient de répondre.
        return current.player == GameEngine.WHITE ? 2 : 1;
    }

    private int getRedoStepCount() {
        if (historyIndex >= history.size() - 1) {
            return 0;
        }

        if (mode.getSelectedIndex() != 1) {
            return 1;
        }

        // Le deuxième instantané indique si l'IA a répondu.
        if (historyIndex + 2 < history.size()
                && history.get(historyIndex + 2).player
                == GameEngine.WHITE) {
            return 2;
        }

        return 1;
    }

    private void undoMove() {
        int steps = getUndoStepCount();

        if (aiThinking || moveAnimating || steps == 0 || historyIndex < steps) {
            return;
        }

        historyIndex -= steps;
        restoreSnapshot("Coup annulé");
    }

    private void redoMove() {
        int steps = getRedoStepCount();

        if (aiThinking || moveAnimating || steps == 0
                || historyIndex + steps >= history.size()) {
            return;
        }

        historyIndex += steps;
        restoreSnapshot("Coup rétabli");
    }

    private void saveGame() {
        if (aiThinking || moveAnimating) {
            JOptionPane.showMessageDialog(
                    this,
                    "Attendez la fin du calcul de l'IA.",
                    "Sauvegarde impossible",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Sauvegarder NJOKA DAMES");
        chooser.setSelectedFile(
                new File("Ma-partie.njoka")
        );
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Partie NJOKA (*.njoka)", "njoka"
        ));

        if (chooser.showSaveDialog(this)
                != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File target = chooser.getSelectedFile();

        if (!target.getName().toLowerCase().endsWith(".njoka")) {
            target = new File(target.getParentFile(),
                    target.getName() + ".njoka");
        }

        if (target.exists()) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "Ce fichier existe déjà. Voulez-vous le remplacer ?",
                    "Confirmer le remplacement",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );

            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
        }

        Properties data = new Properties();
        data.setProperty("version", "1");
        data.setProperty("player",
                Integer.toString(game.getCurrentPlayer()));
        data.setProperty("mode",
                Integer.toString(mode.getSelectedIndex()));
        data.setProperty("difficulty",
                Integer.toString(difficulty.getSelectedIndex()));

        int[][] board = game.getBoard();

        for (int r = 0; r < GameEngine.SIZE; r++) {
            StringBuilder line = new StringBuilder();

            for (int c = 0; c < GameEngine.SIZE; c++) {
                if (c > 0) line.append(",");
                line.append(board[r][c]);
            }

            data.setProperty("row." + r, line.toString());
        }

        Path temporary = null;

        try {
            Path parent = target.toPath().toAbsolutePath().getParent();
            temporary = Files.createTempFile(
                    parent, "njoka-", ".tmp"
            );

            try (OutputStream output =
                    Files.newOutputStream(temporary)) {
                data.store(output, "NJOKA DAMES - Partie sauvegardee");
            }

            try {
                Files.move(
                        temporary,
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(
                        temporary,
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            status.setText("Partie sauvegardée.");
            JOptionPane.showMessageDialog(
                    this,
                    "Votre partie a été sauvegardée avec succès.",
                    "NJOKA DAMES",
                    JOptionPane.INFORMATION_MESSAGE
            );

        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Impossible de sauvegarder : " + ex.getMessage(),
                    "Erreur de sauvegarde",
                    JOptionPane.ERROR_MESSAGE
            );
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void loadGame() {
        if (aiThinking || moveAnimating) {
            JOptionPane.showMessageDialog(
                    this,
                    "Attendez la fin du calcul de l'IA.",
                    "Chargement impossible",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Charger une partie NJOKA DAMES");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Partie NJOKA (*.njoka)", "njoka"
        ));

        if (chooser.showOpenDialog(this)
                != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Properties data = new Properties();
        Path savePath = chooser.getSelectedFile().toPath();

        try {
            long fileSize = Files.size(savePath);

            if (fileSize > MAX_SAVE_FILE_SIZE) {
                JOptionPane.showMessageDialog(
                        this,
                        "Ce fichier dépasse la taille maximale autorisée de 64 Ko.",
                        "Fichier trop volumineux",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }

            try (InputStream input = Files.newInputStream(savePath)) {
                data.load(input);
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Lecture impossible : " + ex.getMessage(),
                    "Erreur de chargement",
                    JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        try {
            if (!"1".equals(data.getProperty("version"))) {
                throw new IllegalArgumentException(
                        "Version de sauvegarde inconnue."
                );
            }

            int player = Integer.parseInt(
                    data.getProperty("player", "")
            );
            int savedMode = Integer.parseInt(
                    data.getProperty("mode", "")
            );
            int savedDifficulty = Integer.parseInt(
                    data.getProperty("difficulty", "")
            );

            if (savedMode < 0 || savedMode > 1
                    || savedDifficulty < 0 || savedDifficulty > 4) {
                throw new IllegalArgumentException(
                        "Paramètres de partie invalides."
                );
            }

            int[][] board = new int[GameEngine.SIZE][GameEngine.SIZE];

            for (int r = 0; r < GameEngine.SIZE; r++) {
                String row = data.getProperty("row." + r);

                if (row == null) {
                    throw new IllegalArgumentException(
                            "Ligne " + r + " manquante."
                    );
                }

                String[] values = row.split(",", -1);

                if (values.length != GameEngine.SIZE) {
                    throw new IllegalArgumentException(
                            "Ligne " + r + " invalide."
                    );
                }

                for (int c = 0; c < GameEngine.SIZE; c++) {
                    board[r][c] = Integer.parseInt(values[c].trim());
                }
            }

            // Le constructeur valide les pièces et les cases jouables.
            GameEngine restored = new GameEngine(board, player);

            int whitePieces = restored.countPieces(GameEngine.WHITE);
            int blackPieces = restored.countPieces(GameEngine.BLACK);

            if (whitePieces > 20 || blackPieces > 20
                    || (whitePieces == 0 && blackPieces == 0)) {
                throw new IllegalArgumentException(
                        "Nombre de pièces incohérent."
                );
            }

            mode.setSelectedIndex(savedMode);
            difficulty.setSelectedIndex(savedDifficulty);

            game = restored;
            history.clear();
            historyIndex = -1;
            saveSnapshot();

            candidates.clear();
            selectedSquare = -1;
            pathIndex = 1;
            paused = false;
            aiThinking = false;

            updateInformation();
            refreshBoard();

            status.setText("Partie chargée avec succès.");

            if (game.isGameOver()) {
                showWinner();
            } else if (savedMode == 1
                    && game.getCurrentPlayer() == GameEngine.BLACK) {
                startAI();
            }

        } catch (RuntimeException ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Fichier NJOKA invalide ou endommagé : "
                    + ex.getMessage(),
                    "Chargement refusé",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    private void togglePause() {
        if (aiThinking || moveAnimating || game.isGameOver()) {
            return;
        }

        paused = !paused;

        if (paused) {
            status.setText("PARTIE EN PAUSE.");
        } else {
            status.setText(
                    game.getCurrentPlayer() == GameEngine.WHITE
                    ? "Partie reprise — Au tour des Blancs."
                    : "Partie reprise — Au tour des Noirs."
            );
        }

        refreshBoard();
    }

    private void newGame() {
        boardPanel.cancelMoveAnimation();
        moveAnimating = false;
        game = new GameEngine();
        history.clear();
        historyIndex = -1;
        saveSnapshot();

        candidates.clear();
        selectedSquare = -1;
        pathIndex = 1;
        aiThinking = false;
        moveAnimating = false;
        paused = false;

        status.setText("Nouvelle partie — Les Blancs commencent.");

        updateInformation();
        refreshBoard();
    }

    private void updateInformation() {
        int white = game.countPieces(GameEngine.WHITE);
        int black = game.countPieces(GameEngine.BLACK);

        pieces.setText(
                "<html><div style='line-height:1.8'>"
                + "Blancs : <b>" + white + "</b><br>"
                + "Noirs : <b>" + black + "</b>"
                + "</div></html>"
        );

        turnIndicator.setText(
                game.getCurrentPlayer() == GameEngine.WHITE
                ? "BLANCS"
                : "NOIRS"
        );

        turnIndicator.setForeground(
                game.getCurrentPlayer() == GameEngine.WHITE
                ? Theme.GOLD_LIGHT
                : Theme.MUTED
        );
    }

    private int selectedDifficulty() {
        switch (difficulty.getSelectedIndex()) {
            case 0:
                return DraughtsAI.DIFFICULTY_EASY;
            case 1:
                return DraughtsAI.DIFFICULTY_MEDIUM;
            case 2:
                return DraughtsAI.DIFFICULTY_HARD;
            case 3:
                return DraughtsAI.DIFFICULTY_EXPERT;
            case 4:
                return DraughtsAI.DIFFICULTY_MASTER;
            default:
                return DraughtsAI.DIFFICULTY_MEDIUM;
        }
    }

    private void handleSquare(int square) {
        if (paused || aiThinking || moveAnimating || game.isGameOver()) {
            return;
        }

        if (mode.getSelectedIndex() == 1
                && game.getCurrentPlayer() == GameEngine.BLACK) {
            return;
        }

        if (selectedSquare >= 0) {
            List<Move> matching = new ArrayList<>();

            for (Move move : candidates) {
                List<Integer> path = move.getPath();

                if (path.size() > pathIndex
                        && path.get(pathIndex) == square) {
                    matching.add(move);
                }
            }

            if (!matching.isEmpty()) {
                candidates = matching;
                pathIndex++;

                boolean hasContinuation = false;

                for (Move move : candidates) {
                    if (move.getPath().size() > pathIndex) {
                        hasContinuation = true;
                        break;
                    }
                }

                if (!hasContinuation) {
                    applySelectedMove(candidates.get(0));
                } else {
                    status.setText("Continuez votre prise multiple...");
                    refreshBoard();
                }

                return;
            }
        }

        selectPiece(square);
    }

    private void selectPiece(int square) {
        int row = square / GameEngine.SIZE;
        int col = square % GameEngine.SIZE;

        int piece = game.getPiece(row, col);

        if (piece == GameEngine.EMPTY
                || Integer.signum(piece) != game.getCurrentPlayer()) {

            selectedSquare = -1;
            candidates.clear();
            refreshBoard();
            return;
        }

        candidates = new ArrayList<>();

        for (Move move : game.getLegalMoves()) {
            if (move.getFrom() == square) {
                candidates.add(move);
            }
        }

        if (candidates.isEmpty()) {
            selectedSquare = -1;
            status.setText("Aucun coup légal pour cette pièce.");
        } else {
            selectedSquare = square;
            pathIndex = 1;
            status.setText("Choisissez une destination.");
        }

        refreshBoard();
    }

    private void animateAndApplyMove(
            Move move,
            GameEngine expectedGame,
            boolean fromAI
    ) {
        if (move == null || expectedGame != game || moveAnimating) {
            if (fromAI) {
                aiThinking = false;
                refreshBoard();
            }
            return;
        }

        final GameEngine animationGame = game;
        final int[][] initialBoard = animationGame.getBoard();

        moveAnimating = true;
        selectedSquare = -1;
        candidates.clear();
        pathIndex = 1;

        status.setText(fromAI
                ? "L'IA joue..."
                : "Déplacement en cours...");

        boardPanel.animateMove(initialBoard, move, () -> {
            if (game != animationGame) {
                return;
            }

            try {
                game.applyMove(move);
                saveSnapshot();

                moveAnimating = false;
                if (fromAI) {
                    aiThinking = false;
                }

                updateInformation();
                refreshBoard();

                if (game.isGameOver()) {
                    showWinner();
                } else if (mode.getSelectedIndex() == 1
                        && game.getCurrentPlayer() == GameEngine.BLACK) {
                    startAI();
                } else {
                    status.setText(
                            game.getCurrentPlayer() == GameEngine.WHITE
                            ? "Au tour des Blancs."
                            : "Au tour des Noirs."
                    );
                }
            } catch (RuntimeException ex) {
                moveAnimating = false;
                if (fromAI) {
                    aiThinking = false;
                }
                status.setText("Impossible de valider ce déplacement.");
                refreshBoard();
                LOGGER.log(Level.SEVERE, "Impossible de valider le déplacement.", ex);
            }
        });

        refreshBoard();
    }

    private void applySelectedMove(Move move) {
        animateAndApplyMove(move, game, false);
    }

    private void startAI() {
        aiThinking = true;
        status.setText("L'intelligence artificielle réfléchit...");
        refreshBoard();

        final GameEngine thinkingGame = game;
        final int difficultyLevel = selectedDifficulty();

        SwingWorker<Move, Void> worker =
                new SwingWorker<Move, Void>() {

            @Override
            protected Move doInBackground() {
                return ai.chooseMove(
                        thinkingGame,
                        difficultyLevel
                );
            }

            @Override
            protected void done() {
                // Une nouvelle partie a pu être lancée entre-temps.
                if (game != thinkingGame) {
                    return;
                }

                try {
                    Move move = get();

                    if (move != null && !game.isGameOver()) {
                        animateAndApplyMove(move, thinkingGame, true);
                        return;
                    }

                    aiThinking = false;
                    updateInformation();
                    refreshBoard();

                    if (game.isGameOver()) {
                        showWinner();
                    } else {
                        status.setText("L'IA n'a proposé aucun coup.");
                    }

                } catch (Exception ex) {
                    aiThinking = false;
                    status.setText(
                            "Erreur pendant le calcul de l'IA."
                    );
                    refreshBoard();
                    LOGGER.log(Level.SEVERE, "Erreur pendant le calcul de l'IA.", ex);
                }
            }
        };

        worker.execute();
    }

    private void showWinner() {
        int winner = game.getWinner();

        String message = winner == GameEngine.WHITE
                ? "Les Blancs remportent la partie !"
                : "Les Noirs remportent la partie !";

        status.setText(message);
        refreshBoard();

        JOptionPane.showMessageDialog(
                this,
                message,
                "Fin de partie",
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Main::new);
    }
}
