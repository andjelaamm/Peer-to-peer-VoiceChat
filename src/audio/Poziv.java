package audio;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;


public class Poziv {

    private final DatagramSocket udpSocket;
    private final AudioSender sender;
    private final AudioReceiver receiver;
    private final Thread senderThread;
    private final Thread receiverThread;

    public Poziv(int localUdpPort, InetAddress peerAddress, int peerUdpPort) throws SocketException {
        this.udpSocket = new DatagramSocket(localUdpPort);

        this.sender = new AudioSender(udpSocket, peerAddress, peerUdpPort);
        this.receiver = new AudioReceiver(udpSocket);

        this.senderThread = new Thread(sender, "AudioSender-Thread");
        this.receiverThread = new Thread(receiver, "AudioReceiver-Thread");
    }

    public void start() {
        senderThread.start();
        receiverThread.start();
    }

    public void stop() {
        sender.stopSending();
        receiver.stopReceiving();
        udpSocket.close();
    }
}
