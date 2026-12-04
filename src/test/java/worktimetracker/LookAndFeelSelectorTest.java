package worktimetracker;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.time.Clock;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class LookAndFeelSelectorTest {
    @TempDir
    Path tempDir;

    @Test
    void selectorStartsWithCurrentLookAndFeelAndChangesItWithoutLosingInput() throws Exception {
        TaskService service = new TaskService(new TaskRepository(tempDir.resolve("tasks.db")), Clock.systemUTC());
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel original = UIManager.getLookAndFeel();
            try {
                DayView view = new DayView(service);
                JPanel sidebar = (JPanel) ((BorderLayout) view.getLayout()).getLayoutComponent(BorderLayout.WEST);
                JPanel selectorPanel = (JPanel) ((BorderLayout) sidebar.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
                JLabel label = (JLabel) selectorPanel.getComponent(0);
                JComboBox<?> selector = (JComboBox<?>) selectorPanel.getComponent(1);
                assertEquals(selector, label.getLabelFor());
                UIManager.LookAndFeelInfo[] options = UIManager.getInstalledLookAndFeels();
                assertEquals(original.getClass().getName(), options[selector.getSelectedIndex()].getClassName());

                JTextField input = findTextField(view);
                assertNotNull(input);
                input.setText("Work in progress");
                String target = original.getClass().getName().equals("javax.swing.plaf.nimbus.NimbusLookAndFeel")
                        ? "javax.swing.plaf.metal.MetalLookAndFeel"
                        : "javax.swing.plaf.nimbus.NimbusLookAndFeel";
                int targetIndex = -1;
                for (int i = 0; i < options.length; i++) {
                    if (options[i].getClassName().equals(target)) {
                        targetIndex = i;
                        break;
                    }
                }
                selector.setSelectedIndex(targetIndex);
                assertEquals(target, UIManager.getLookAndFeel().getClass().getName());
                assertEquals("Work in progress", input.getText());
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            } finally {
                try {
                    UIManager.setLookAndFeel(original);
                } catch (Exception exception) {
                    throw new RuntimeException(exception);
                }
            }
        });
    }

    private JTextField findTextField(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JTextField field && field.getColumns() == 30) {
                return field;
            }
            if (component instanceof Container child) {
                JTextField field = findTextField(child);
                if (field != null) {
                    return field;
                }
            }
        }
        return null;
    }
}
