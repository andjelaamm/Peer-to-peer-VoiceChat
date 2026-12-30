package audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;


public class AudioSender implements Runnable {

    public static final int SAMPLE_RATE = 16000;      // 16 kHz
    public static final int CHUNK_SIZE = 640;         // 20ms zvuka (16000Hz * 2B * 0.02s)
    public static final int HEADER_SIZE = 4;          // 4 bajta za redni broj paketa

    private final DatagramSocket udpSocket;
    private final InetAddress peerAddress;
    private final int peerUdpPort;

    private volatile boolean running = true;
    private TargetDataLine microphone;

    public AudioSender(DatagramSocket udpSocket, InetAddress peerAddress, int peerUdpPort) {
        this.udpSocket = udpSocket;
        this.peerAddress = peerAddress;
        this.peerUdpPort = peerUdpPort;
    }

    public void stopSending() {
        running = false;
        if (microphone != null) {
            microphone.stop();
            microphone.close();
        }
    }

    @Override
    public void run() {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        DataLine.Info micInfo = new DataLine.Info(TargetDataLine.class, format);

        if (!AudioSystem.isLineSupported(micInfo)) {
            System.out.println("Mikrofon ne podrzava format: " + format);
            return;
        }

        try {
            microphone = (TargetDataLine) AudioSystem.getLine(micInfo);
            microphone.open(format);
            microphone.start();

            byte[] audioBuffer = new byte[CHUNK_SIZE];
            int rbPaketa = 0;

            while (running) {
                int bytesRead = microphone.read(audioBuffer, 0, audioBuffer.length);
                if (bytesRead <= 0) {
                    continue;
                }

                ByteBuffer packetBuffer = ByteBuffer.allocate(HEADER_SIZE + bytesRead);
                packetBuffer.putInt(rbPaketa);
                packetBuffer.put(audioBuffer, 0, bytesRead);

                byte[] packetData = packetBuffer.array();
                DatagramPacket packet = new DatagramPacket(
                        packetData, packetData.length, peerAddress, peerUdpPort);

                udpSocket.send(packet);
                rbPaketa++;
            }
        } catch (Exception e) {
            if (running) {
                System.out.println("Greska pri slanju audio paketa: " + e.getMessage());
            }
        } finally {
            if (microphone != null && microphone.isOpen()) {
                microphone.close();
            }
        }
    }
}
