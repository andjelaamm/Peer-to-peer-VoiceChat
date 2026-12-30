package view;

import audio.Poziv;

import javax.swing.*;
import java.awt.*;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;


public class Gui extends JFrame {

    private final JTextField tcpPortField = new JTextField("6000", 5);
    private final JTextField udpPortField = new JTextField("5000", 5);
    private final JButton listenButton = new JButton("Pokreni osluskivanje");

    private final JTextField peerIpField = new JTextField("127.0.0.1", 10);
    private final JTextField peerTcpPortField = new JTextField("6000", 5);
    private final JButton callButton = new JButton("Pozovi");
    private final JButton hangupButton = new JButton("Prekini vezu");

    private final JTextArea logArea = new JTextArea(14, 45);
    private final JLabel statusLabel = new JLabel("Status: neaktivan");

    private ServerSocket serverSocket;
    private Socket signalingSocket;
    private Poziv callSession;

    private volatile boolean listening = false;
    private volatile boolean inCall = false;

    public Gui() {
        super("Voice Chat P2P");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        buildUi();
        pack();
        setLocationRelativeTo(null);
    }

    private void buildUi() {
        JPanel top = new JPanel(new GridLayout(2, 1, 5, 5));

        JPanel listenPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        listenPanel.add(new JLabel("Moj TCP port:"));
        listenPanel.add(tcpPortField);
        listenPanel.add(new JLabel("Moj UDP port:"));
        listenPanel.add(udpPortField);
        listenPanel.add(listenButton);

        JPanel callPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        callPanel.add(new JLabel("IP sagovornika:"));
        callPanel.add(peerIpField);
        callPanel.add(new JLabel("TCP port:"));
        callPanel.add(peerTcpPortField);
        callPanel.add(callButton);
        callPanel.add(hangupButton);

        top.add(listenPanel);
        top.add(callPanel);

        logArea.setEditable(false);
        JScrollPane scrollPane = new JScrollPane(logArea);

        hangupButton.setEnabled(false);

        add(top, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        listenButton.addActionListener(e -> startListening());
        callButton.addActionListener(e -> startCall());
        hangupButton.addActionListener(e -> hangUp());
    }

    //pomocne metode

    private void log(String message) {
        SwingUtilities.invokeLater(() -> logArea.append(message + "\n"));
    }

    private void setStatus(String status) {
        SwingUtilities.invokeLater(() -> statusLabel.setText("Status: " + status));
    }

    private void setInCallState(boolean active) {
        inCall = active;
        SwingUtilities.invokeLater(() -> {
            callButton.setEnabled(!active);
            hangupButton.setEnabled(active);
        });
    }


    private void startListening() {
        if (listening) {
            log("Vec osluskujem dolazne pozive.");
            return;
        }

        int tcpPort;
        try {
            tcpPort = Integer.parseInt(tcpPortField.getText().trim());
        } catch (NumberFormatException ex) {
            log("Neispravan TCP port.");
            return;
        }

        listening = true;
        listenButton.setEnabled(false);
        tcpPortField.setEnabled(false);

        Thread serverThread = new Thread(() -> listen(tcpPort), "TCP-Server-Thread");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private void listen(int tcpPort) {
        try {
            serverSocket = new ServerSocket(tcpPort);
            log("Osluskujem dolazne pozive na TCP portu " + tcpPort + " ...");
            setStatus("osluskujem na portu " + tcpPort);

            while (listening) {
                Socket incoming = serverSocket.accept();

                if (inCall) {
                    // vec smo u pozivu (odbijamo dolazni poziv)
                    log("Odbijen poziv od " + incoming.getInetAddress().getHostAddress() + " (vec u pozivu).");
                    incoming.close();
                    continue;
                }

                dolazniPoziv(incoming);
            }
        } catch (IOException e) {
            if (listening) {
                log("Greska na TCP serveru: " + e.getMessage());
            }
        }
    }

    private void dolazniPoziv(Socket incoming) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(incoming.getInputStream()));
            PrintWriter out = new PrintWriter(incoming.getOutputStream(), true);

            String requestLine = in.readLine();
            if (requestLine == null || !requestLine.startsWith("HELLO ")) {
                log("Primljen nepoznat zahtev, poziv odbijen.");
                incoming.close();
                return;
            }

            int peerUdpPort = Integer.parseInt(requestLine.substring("HELLO ".length()).trim());
            InetAddress peerAddress = incoming.getInetAddress();
            int myUdpPort = Integer.parseInt(udpPortField.getText().trim());

            out.println("HELLO_ACK " + myUdpPort);

            log("Dolazni poziv od " + peerAddress.getHostAddress() + " prihvacen.");
            setStatus("u pozivu sa " + peerAddress.getHostAddress());

            signalingSocket = incoming;
            callSession = new Poziv(myUdpPort, peerAddress, peerUdpPort);
            callSession.start();
            setInCallState(true);

            cekajPrekid(in);

        } catch (Exception e) {
            log("Greska pri prihvatanju poziva: " + e.getMessage());
        }
    }


    private void startCall() {
        if (inCall) {
            log("Vec ste u pozivu.");
            return;
        }

        String peerIp = peerIpField.getText().trim();
        int peerTcpPort;
        int myUdpPort;
        try {
            peerTcpPort = Integer.parseInt(peerTcpPortField.getText().trim());
            myUdpPort = Integer.parseInt(udpPortField.getText().trim());
        } catch (NumberFormatException ex) {
            log("Neispravan port.");
            return;
        }

        callButton.setEnabled(false);
        Thread callThread = new Thread(() -> odlazniPoziv(peerIp, peerTcpPort, myUdpPort), "TCP-Client-Thread");
        callThread.setDaemon(true);
        callThread.start();
    }

    private void odlazniPoziv(String peerIp, int peerTcpPort, int myUdpPort) {
        try {
            log("Pozivam " + peerIp + ":" + peerTcpPort + " ...");
            Socket socket = new Socket(peerIp, peerTcpPort);

            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            out.println("HELLO " + myUdpPort);
            String response = in.readLine();

            if (response == null || !response.startsWith("HELLO_ACK ")) {
                log("Sagovornik nije prihvatio poziv.");
                socket.close();
                SwingUtilities.invokeLater(() -> callButton.setEnabled(true));
                return;
            }

            int peerUdpPort = Integer.parseInt(response.substring("HELLO_ACK ".length()).trim());
            InetAddress peerAddress = socket.getInetAddress();

            log("Poziv uspostavljen sa " + peerIp);
            setStatus("u pozivu sa " + peerIp);

            signalingSocket = socket;
            callSession = new Poziv(myUdpPort, peerAddress, peerUdpPort);
            callSession.start();
            setInCallState(true);

            cekajPrekid(in);

        } catch (IOException e) {
            log("Ne mogu da uspostavim vezu: " + e.getMessage());
            SwingUtilities.invokeLater(() -> callButton.setEnabled(true));
        }
    }

    
    //nit blokira na in.readLine() i ceka BYE poruku ili prekid konekcije

    private void cekajPrekid(BufferedReader in) {
        Thread monitorThread = new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.equals("BYE")) {
                        log("Sagovornik je prekinuo poziv.");
                        break;
                    }
                }
            } catch (IOException e) {
                if (inCall) {
                    log("Veza sa sagovornikom je izgubljena.");
                }
            }
            endCall(false);
        }, "TCP-Monitor-Thread");
        monitorThread.setDaemon(true);
        monitorThread.start();
    }


    private void hangUp() {
        if (!inCall) {
            return;
        }
        try {
            if (signalingSocket != null && !signalingSocket.isClosed()) {
                PrintWriter out = new PrintWriter(signalingSocket.getOutputStream(), true);
                out.println("BYE");
            }
        } catch (IOException ignored) {
            // veza je verovatno vec prekinuta
        }
        log("Prekidate poziv.");
        endCall(true);
    }

    private void endCall(boolean closeSocket) {
        if (callSession == null && signalingSocket == null) {
            return; // poziv je vec zavrsen (izbegavamo dvostruku obradu)
        }

        setInCallState(false);
        setStatus(listening ? "osluskujem" : "neaktivan");

        if (callSession != null) {
            callSession.stop();
            callSession = null;
        }
        if (closeSocket && signalingSocket != null) {
            try {
                signalingSocket.close();
            } catch (IOException ignored) {
            }
        }
        signalingSocket = null;

        SwingUtilities.invokeLater(() -> callButton.setEnabled(true));
        log("Poziv zavrsen.");
    }
}
