package io.github.zapolyarnydev.acre.bridge;

import io.github.zapolyarnydev.acre.bridge.integration.*;
import io.github.zapolyarnydev.acre.bridge.server.BridgeServer;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.*;
import javax.swing.*;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.World2;

public final class WorldPainterBridge implements AutoCloseable {
    private static final String KEY = "io.github.zapolyarnydev.acre.connection";
    private final JDialog window;
    private final Timer monitor;
    private final BridgeServer server;
    private final JFrame owner;

    public static void start(Object world, Object dimension, Object wp) throws Exception {
        FutureTask<Void> task =
                new FutureTask<>(
                        () -> {
                            var editor = Class.forName("org.pepsoft.worldpainter.App");
                            JFrame app =
                                    (JFrame) editor.getMethod("getInstanceIfExists").invoke(null);
                            if (app == null)
                                throw new IllegalStateException(
                                        "Start from WorldPainter's Tools menu");
                            if (app.getRootPane().getClientProperty(KEY)
                                    instanceof JDialog existing) {
                                existing.setVisible(true);
                                existing.toFront();
                                throw new IllegalStateException("wp-acre is already running");
                            }
                            new WorldPainterBridge(
                                    app,
                                    new EditorState((World2) world, (Dimension) dimension),
                                    wp);
                            return null;
                        });
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
        try {
            task.get();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause().toString(), e.getCause());
        }
    }

    private WorldPainterBridge(JFrame owner, EditorState initial, Object wp) throws Exception {
        this.owner = owner;
        EditorAccess editor = EditorAccess.live(owner);
        if (!initial.matches(editor.get()))
            throw new IllegalStateException("Reopen the script for the active dimension");
        server = new BridgeServer(AcreHome.current(), editor, wp, this::close);
        window = new JDialog(owner, "wp-acre", false);
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var status = new JLabel("Java access enabled");
        var stop = new JButton("Stop");
        stop.addActionListener(event -> close());
        var panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 8));
        panel.add(status);
        panel.add(stop);
        window.add(panel);
        window.addWindowListener(
                new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        close();
                    }
                });
        monitor =
                new Timer(
                        500,
                        event -> {
                            if (!owner.isDisplayable()) {
                                close();
                                return;
                            }
                            EditorState state = editor.get();
                            server.refresh(state);
                            status.setText(
                                    state == null ? "Waiting for a world" : "Java access enabled");
                        });
        server.start();
        owner.getRootPane().putClientProperty(KEY, window);
        window.pack();
        window.setLocationRelativeTo(owner);
        window.setVisible(true);
        monitor.start();
    }

    @Override
    public void close() {
        monitor.stop();
        server.close();
        if (owner.getRootPane().getClientProperty(KEY) == window)
            owner.getRootPane().putClientProperty(KEY, null);
        window.dispose();
    }
}
