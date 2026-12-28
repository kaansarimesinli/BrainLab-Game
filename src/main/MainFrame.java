package main;

import javax.swing.*;
import java.awt.*;

import components.Resources;
import panels.*;

public class MainFrame extends JFrame{

    public MainFrame() {
        setUndecorated(true);
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (UnsupportedOperationException ignored) {
            setBackground(new Color(15, 17, 23));
        }
        setIconImage(Resources.icon("src/resources/icons/gameImageIcon.png").getImage());

        add(new MainPanel());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(800, 800);
        setLocationRelativeTo(null);
        setResizable(false);
        setVisible(true);
    }
}
