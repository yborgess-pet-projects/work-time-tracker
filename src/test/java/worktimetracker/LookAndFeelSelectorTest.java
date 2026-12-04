package worktimetracker;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookAndFeelSelectorTest {
    @TempDir
    Path tempDir;

    @Test
    void defaultLookAndFeelIsFlatLight() throws Exception {
        TaskService service = new TaskService(new TaskRepository(tempDir.resolve("default.db")), Clock.systemUTC());
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel original = UIManager.getLookAndFeel();
            try {
                WorkTimeTracker.setDefaultLookAndFeel();
                assertEquals(FlatLightLaf.class, UIManager.getLookAndFeel().getClass());
                DayView view = new DayView(service);
                JPanel sidebar = (JPanel) ((BorderLayout) view.getLayout()).getLayoutComponent(BorderLayout.WEST);
                JPanel selectorPanel = (JPanel) ((BorderLayout) sidebar.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
                JComboBox<?> selector = (JComboBox<?>) selectorPanel.getComponent(1);
                assertEquals("FlatLaf Light", selector.getSelectedItem());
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

    @Test
    void flatLafThemesAreAvailableAndCanBeSelected() throws Exception {
        TaskService service = new TaskService(new TaskRepository(tempDir.resolve("themes.db")), Clock.systemUTC());
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel original = UIManager.getLookAndFeel();
            try {
                DayView view = new DayView(service);
                new DayView(service);
                JPanel sidebar = (JPanel) ((BorderLayout) view.getLayout()).getLayoutComponent(BorderLayout.WEST);
                JPanel selectorPanel = (JPanel) ((BorderLayout) sidebar.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
                JComboBox<?> selector = (JComboBox<?>) selectorPanel.getComponent(1);
                JTextField input = findTextField(view);
                assertNotNull(input);
                input.setText("Work in progress");
                UIManager.LookAndFeelInfo[] options = UIManager.getInstalledLookAndFeels();
                String[] themes = {
                        FlatLightLaf.class.getName(), FlatDarkLaf.class.getName(),
                        FlatIntelliJLaf.class.getName(), FlatDarculaLaf.class.getName(),
                        FlatMacLightLaf.class.getName(), FlatMacDarkLaf.class.getName()
                };
                for (String theme : themes) {
                    int index = -1;
                    for (int i = 0; i < options.length; i++) {
                        if (options[i].getClassName().equals(theme)) {
                            assertEquals(-1, index);
                            index = i;
                        }
                    }
                    assertTrue(index >= 0, "Missing theme: " + theme);
                    assertEquals(options[index].getName(), selector.getItemAt(index));
                    selector.setSelectedIndex(index);
                    assertEquals(theme, UIManager.getLookAndFeel().getClass().getName());
                    assertEquals("Work in progress", input.getText());
                }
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
