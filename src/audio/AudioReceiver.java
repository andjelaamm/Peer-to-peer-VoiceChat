package audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.ByteBuffer;


public class AudioReceiver implements Runnable {

    private final DatagramSocket udpSocket;
    private volatile boolean running = true;
    private SourceDataLine speaker;
    private int poslednjiPaket = -1;

    public AudioReceiver(DatagramSocket udpSocket) {
        this.udpSocket = udpSocket;
    }

    public void stopReceiving() {
        running = false;
        if (speaker != null) {
            speaker.stop();
            speaker.close();
        }
    }

    @Override
    public void run() {
        AudioFormat format = new AudioFormat(AudioSender.SAMPLE_RATE, 16, 1, true, false);
        DataLine.Info speakerInfo = new DataLine.Info(SourceDataLine.class, format);

        if (!AudioSystem.isLineSupported(speakerInfo)) {
            System.out.println("Zvucnik ne podrzava format: " + format);
            return;
        }

        try {
            speaker = (SourceDataLine) AudioSystem.getLine(speakerInfo);
            speaker.open(format);
            speaker.start();

            byte[] receiveBuffer = new byte[AudioSender.HEADER_SIZE + AudioSender.CHUNK_SIZE];

            while (running) {
                DatagramPacket packet = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                udpSocket.receive(packet);

                ByteBuffer wrapped = ByteBuffer.wrap(packet.getData(), 0, packet.getLength());
                int rbPaketa = wrapped.getInt();

                if (rbPaketa < poslednjiPaket) {
                    // paket je stigao van redosleda - preskacemo ga
                    continue;
                }
                poslednjiPaket = rbPaketa;

                int audioLength = packet.getLength() - AudioSender.HEADER_SIZE;
                speaker.write(packet.getData(), AudioSender.HEADER_SIZE, audioLength);
            }
        } catch (Exception e) {
            if (running) {
                System.out.println("Greska pri prijemu audio paketa: " + e.getMessage());
            }
        } finally {
            if (speaker != null && speaker.isOpen()) {
                speaker.close();
            }
        }
    }
}
