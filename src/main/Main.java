package main;

import view.Gui;

import javax.swing.SwingUtilities;

public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Gui window = new Gui();
            window.setVisible(true);
        });
    }
}
