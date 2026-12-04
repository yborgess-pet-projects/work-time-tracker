package worktimetracker;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.SQLException;
import java.util.List;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class DescriptionAutocomplete {
    private final JTextField field;
    private final TaskService service;
    private final JList<String> suggestions = new JList<>();
    private final JScrollPane scrollPane = new JScrollPane(suggestions);
    private final Timer refreshTimer = new Timer(120, event -> refresh());
    private Popup popup;

    DescriptionAutocomplete(JTextField field, TaskService service) {
        this.field = field;
        this.service = service;
        refreshTimer.setRepeats(false);
        suggestions.setFocusable(false);
        suggestions.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestions.getAccessibleContext().setAccessibleName("Saved task descriptions");
        scrollPane.setFocusable(false);

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                queueRefresh();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                queueRefresh();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                queueRefresh();
            }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent event) {
                dismiss();
            }
        });
        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                handleKey(event);
            }
        });
        suggestions.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = suggestions.locationToIndex(event.getPoint());
                if (SwingUtilities.isLeftMouseButton(event) && row >= 0
                        && suggestions.getCellBounds(row, row).contains(event.getPoint())) {
                    suggestions.setSelectedIndex(row);
                    acceptSelection();
                }
            }
        });
    }

    void acceptSelection() {
        String selected = popup == null ? null : suggestions.getSelectedValue();
        if (selected != null) {
            field.setText(selected);
        }
        dismiss();
    }

    void dismiss() {
        refreshTimer.stop();
        if (popup != null) {
            popup.hide();
            popup = null;
            field.setFocusTraversalKeysEnabled(true);
        }
    }

    private void queueRefresh() {
        dismiss();
        if (!field.getText().isBlank()) {
            refreshTimer.restart();
        }
    }

    private void refresh() {
        if (!field.isFocusOwner() || !field.isShowing() || !field.isEnabled()) {
            return;
        }
        List<String> matches;
        try {
            matches = service.suggestDescriptions(field.getText());
        } catch (SQLException exception) {
            // Suggestion lookup must not interrupt typing or starting tasks.
            return;
        }
        if (matches.isEmpty()) {
            return;
        }
        suggestions.setListData(matches.toArray(String[]::new));
        suggestions.clearSelection();
        suggestions.setVisibleRowCount(Math.min(6, matches.size()));
        SwingUtilities.updateComponentTreeUI(scrollPane);
        scrollPane.getViewport().setViewPosition(new Point());
        scrollPane.setPreferredSize(null);
        Dimension size = new Dimension(field.getWidth(), scrollPane.getPreferredSize().height);
        scrollPane.setPreferredSize(size);
        Point location = field.getLocationOnScreen();
        popup = PopupFactory.getSharedInstance().getPopup(field, scrollPane, location.x, location.y - size.height);
        popup.show();
        field.setFocusTraversalKeysEnabled(false);
    }

    private void handleKey(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.VK_ESCAPE && (popup != null || refreshTimer.isRunning())) {
            dismiss();
            event.consume();
            return;
        }
        if (popup == null) {
            return;
        }

        int selected = suggestions.getSelectedIndex();
        int last = suggestions.getModel().getSize() - 1;
        switch (event.getKeyCode()) {
            case KeyEvent.VK_DOWN -> select(Math.min(selected + 1, last));
            case KeyEvent.VK_UP -> select(selected < 0 ? last : Math.max(0, selected - 1));
            case KeyEvent.VK_TAB -> {
                if (event.isShiftDown()) {
                    dismiss();
                    field.transferFocusBackward();
                } else if (selected >= 0) {
                    acceptSelection();
                } else {
                    dismiss();
                    field.transferFocus();
                }
            }
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void select(int index) {
        suggestions.setSelectedIndex(index);
        suggestions.ensureIndexIsVisible(index);
    }
}
