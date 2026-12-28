package com.cracker.gui.dialog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.cracker.design.Design;
import com.cracker.design.HopperChunks;
import com.cracker.exception.AppException;
import com.cracker.gui.components.WrapLayout;
import com.cracker.manipulation.Reversal;
import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.ChunkPos;
import com.cracker.translation.ErrorKey;
import com.cracker.translation.MessageKey;
import com.cracker.translation.OperationKey;
import com.cracker.translation.Translations;

/*
 * Top down view of the hoppers of a design. The user numbers them in the order they were read
 * and the coordinates of the reversal tab are filled with them.
 */
@SuppressWarnings("serial")
public class HopperPickerDialog extends JPanel {

    /* Block coordinates of hoppers 1 to 16, and the tile entities of their chunk. */
    public record Choice(List<BlockPos> blocks, int tileEntities) {}

    private final Design design;
    private final ChunkPos controlChunk;

    private final List<BlockPos> hoppers;
    private final int[] numbers; // 0 while a hopper has none
    private int selected = -1;
    /* Heights whose hoppers are drawn. */
    private final TreeSet<Integer> levels = new TreeSet<>();

    private String typed = "";
    private long typedAt;

    private final View view;
    private final JLabel status = new JLabel(" ");
    private final JButton acceptButton = new JButton();

    private Choice choice;

    HopperPickerDialog(Design design, ChunkPos controlChunk, List<BlockPos> hoppers, Consumer<Boolean> close) {

        this.design = design;
        this.controlChunk = controlChunk;
        this.hoppers = hoppers;
        this.numbers = new int[hoppers.size()];
        for (BlockPos hopper : hoppers) levels.add(hopper.y);
        this.view = new View();

        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JTextArea help = new JTextArea(Translations.INSTANCE.get(MessageKey.PICKER_HELP));
        help.setEditable(false);
        help.setFocusable(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setOpaque(false);
        help.setColumns(40);

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.add(help, BorderLayout.NORTH);

        if (levels.size() > 1) {
            JPanel levelRow = new JPanel(new WrapLayout());
            levelRow.add(new JLabel("Y"));

            for (Integer height : levels) {
                JCheckBox check = new JCheckBox(String.valueOf(height), true);
                check.addActionListener(e -> {
                    if (check.isSelected()) levels.add(height);
                    else levels.remove(height);
                    selected = -1;
                    view.repaint();
                    view.requestFocusInWindow();
                });
                levelRow.add(check);
            }

            top.add(levelRow, BorderLayout.SOUTH);
        }

        add(top, BorderLayout.NORTH);
        add(view, BorderLayout.CENTER);

        JButton clearButton = new JButton(Translations.INSTANCE.get(MessageKey.CLEAR));
        clearButton.addActionListener(e -> {
            java.util.Arrays.fill(numbers, 0);
            refresh();
            view.requestFocusInWindow();
        });

        JButton cancelButton = new JButton(Translations.INSTANCE.get(MessageKey.CANCEL));
        cancelButton.addActionListener(e -> close.accept(false));

        acceptButton.setText(Translations.INSTANCE.get(MessageKey.ACCEPT));
        acceptButton.addActionListener(e -> {
            choice = currentChoice();
            if (choice != null) close.accept(true);
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(clearButton);
        buttons.add(cancelButton);
        buttons.add(acceptButton);

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        statusRow.add(status);
        bottom.add(statusRow);
        bottom.add(buttons);

        add(bottom, BorderLayout.SOUTH);

        refresh();
    }

    public static Choice display(Design design, ChunkPos controlChunk) throws AppException {

        if (!HopperChunks.hasTileEntities(design)) {
            throw new AppException(OperationKey.PICK_HOPPERS, ErrorKey.OLD_DESIGN, design.name());
        }

        /* The setup is around the control chunk; anything further away is only shown if it is all there is. */
        List<BlockPos> hoppers = HopperChunks.hoppers(design, controlChunk, 1);
        if (hoppers.size() < Reversal.HOPPERS) hoppers = HopperChunks.hoppers(design, controlChunk, 7);

        if (hoppers.size() < Reversal.HOPPERS) {
            throw new AppException(OperationKey.PICK_HOPPERS, ErrorKey.NOT_ENOUGH_HOPPERS, design.name(), hoppers.size());
        }

        Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        JDialog dialog = new JDialog(owner, Translations.INSTANCE.get(OperationKey.PICK_HOPPERS),
                JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        HopperPickerDialog panel = new HopperPickerDialog(design, controlChunk, hoppers, accepted -> dialog.dispose());

        dialog.setContentPane(panel);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(panel.view::requestFocusInWindow);
        dialog.setVisible(true);

        return panel.choice;
    }

    /* Null until hoppers 1 to 16 are numbered and share a chunk. */
    Choice currentChoice() {

        BlockPos[] blocks = new BlockPos[Reversal.HOPPERS];

        for (int i = 0; i < numbers.length; i++) {
            if (numbers[i] > 0) blocks[numbers[i] - 1] = hoppers.get(i);
        }

        for (BlockPos block : blocks) {
            if (block == null || block.x >> 4 != blocks[0].x >> 4 || block.z >> 4 != blocks[0].z >> 4) return null;
        }

        return new Choice(List.of(blocks), HopperChunks.tileEntities(design, controlChunk, blocks[0]).size());
    }

    private void refresh() {

        int count = 0;
        for (int number : numbers) {
            if (number > 0) count++;
        }

        boolean complete = currentChoice() != null;
        acceptButton.setEnabled(complete);

        String text = Translations.INSTANCE.get(MessageKey.PICKER_COUNT.key(), count, Reversal.HOPPERS);
        if (count == Reversal.HOPPERS && !complete) text = Translations.INSTANCE.get(MessageKey.PICKER_CHUNKS);

        status.setText(text);
        view.repaint();
    }

    /* Gives a number to a hopper, taking it away from the one that had it. */
    void number(int hopper, int number) {

        for (int i = 0; i < numbers.length; i++) {
            if (numbers[i] == number) numbers[i] = 0;
        }

        numbers[hopper] = number;
        refresh();
    }

    private int nextFreeNumber() {

        for (int number = 1; number <= Reversal.HOPPERS; number++) {
            boolean used = false;
            for (int other : numbers) used |= other == number;
            if (!used) return number;
        }

        return 0;
    }

    private void type(char digit) {

        if (selected < 0) return;

        /* A second digit typed quickly continues the first one. */
        long now = System.currentTimeMillis();
        typed = now - typedAt < 1000 && typed.length() == 1 ? typed + digit : String.valueOf(digit);
        typedAt = now;

        int number = Integer.parseInt(typed);
        if (number > Reversal.HOPPERS) {
            typed = String.valueOf(digit);
            number = Integer.parseInt(typed);
        }

        if (number > 0) number(selected, number);
    }

    private class View extends JPanel {

        private int minX, minZ, columns = 1, rows = 1;

        private View() {

            setPreferredSize(new Dimension(460, 360));
            setFocusable(true);
            setToolTipText("");

            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {

                    requestFocusInWindow();
                    selected = hopperAt(e.getX(), e.getY());
                    typed = "";

                    if (selected >= 0) {
                        if (SwingUtilities.isRightMouseButton(e)) numbers[selected] = 0;
                        else if (e.getClickCount() == 2 && numbers[selected] == 0) numbers[selected] = nextFreeNumber();
                    }

                    refresh();
                }
            });

            addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {

                    if (selected >= 0 && (e.getKeyCode() == KeyEvent.VK_DELETE
                            || e.getKeyCode() == KeyEvent.VK_BACK_SPACE)) {
                        numbers[selected] = 0;
                        typed = "";
                        refresh();
                    }
                }

                @Override
                public void keyTyped(KeyEvent e) {
                    if (Character.isDigit(e.getKeyChar())) type(e.getKeyChar());
                }
            });
        }

        /* Only the area that has visible hoppers, plus a margin, so that they are as big as possible. */
        private void fit() {

            int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            minX = Integer.MAX_VALUE;
            minZ = Integer.MAX_VALUE;

            for (BlockPos hopper : hoppers) {
                if (!levels.contains(hopper.y)) continue;
                minX = Math.min(minX, hopper.x);
                minZ = Math.min(minZ, hopper.z);
                maxX = Math.max(maxX, hopper.x);
                maxZ = Math.max(maxZ, hopper.z);
            }

            if (maxX < minX) minX = minZ = maxX = maxZ = 0;

            minX -= 1;
            minZ -= 1;
            columns = maxX - minX + 2;
            rows = maxZ - minZ + 2;
        }

        private int cell() {
            fit();
            return Math.max(8, Math.min((getWidth() - 1) / columns, (getHeight() - 1) / rows));
        }

        private int left() {
            return (getWidth() - columns * cell()) / 2;
        }

        private int top() {
            return (getHeight() - rows * cell()) / 2;
        }

        /* Screen area of a visible hopper: the ones on top of each other split the cell, the highest first. */
        private Rectangle area(int index) {

            BlockPos hopper = hoppers.get(index);
            int stacked = 0, above = 0;

            for (BlockPos other : hoppers) {
                if (other.x != hopper.x || other.z != hopper.z || !levels.contains(other.y)) continue;
                stacked++;
                if (other.y > hopper.y) above++;
            }

            int cell = cell();
            int top = top() + (hopper.z - minZ) * cell + above * cell / stacked;
            int bottom = top() + (hopper.z - minZ) * cell + (above + 1) * cell / stacked;

            return new Rectangle(left() + (hopper.x - minX) * cell, top, cell, bottom - top);
        }

        private int hopperAt(int x, int y) {

            for (int i = 0; i < hoppers.size(); i++) {
                if (levels.contains(hoppers.get(i).y) && area(i).contains(x, y)) return i;
            }

            return -1;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            int hopper = hopperAt(e.getX(), e.getY());
            if (hopper < 0) return null;
            BlockPos block = hoppers.get(hopper);
            return block.x + " " + block.y + " " + block.z;
        }

        @Override
        protected void paintComponent(Graphics g) {

            super.paintComponent(g);

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int cell = cell(), left = left(), top = top();
            Color grid = new Color(128, 128, 128, 60);
            Color chunk = new Color(230, 160, 40);
            Color accent = UIManager.getColor("Component.accentColor");
            if (accent == null) accent = new Color(60, 120, 220);

            for (int x = 0; x <= columns; x++) {
                g2.setColor((minX + x & 15) == 0 ? chunk : grid);
                g2.drawLine(left + x * cell, top, left + x * cell, top + rows * cell);
            }

            for (int z = 0; z <= rows; z++) {
                g2.setColor((minZ + z & 15) == 0 ? chunk : grid);
                g2.drawLine(left, top + z * cell, left + columns * cell, top + z * cell);
            }

            for (int i = 0; i < hoppers.size(); i++) {

                if (!levels.contains(hoppers.get(i).y)) continue;

                Rectangle area = area(i);

                g2.setColor(numbers[i] > 0 ? accent : new Color(95, 95, 100));
                g2.fillRect(area.x + 2, area.y + 1, area.width - 3, area.height - 1);

                if (i == selected) {
                    g2.setColor(Color.WHITE);
                    g2.drawRect(area.x + 1, area.y, area.width - 2, area.height);
                    g2.drawRect(area.x + 2, area.y + 1, area.width - 4, area.height - 2);
                }

                if (numbers[i] > 0) {
                    String text = String.valueOf(numbers[i]);
                    g2.setFont(g2.getFont().deriveFont(Math.max(8f, Math.min(cell * 0.4f, area.height * 0.8f))));
                    var metrics = g2.getFontMetrics();
                    g2.setColor(Color.WHITE);
                    g2.drawString(text, area.x + (area.width - metrics.stringWidth(text)) / 2,
                            area.y + (area.height + metrics.getAscent() - metrics.getDescent()) / 2);
                }
            }

            g2.dispose();
        }
    }
}
