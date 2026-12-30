# Peer-to-peer VoiceChat
Developed a real-time, one-to-one voice communication application with a peer-to-peer architecture.

Projekat iz predmeta **Računarske mreže i telekomunikacije**.

Peer-to-peer aplikacija za glasovnu komunikaciju između dva računara, bez
centralnog servera. Napisana u Javi, sa Swing grafičkim interfejsom.


## 1. Arhitektura

Aplikacija je **potpuno simetrična** — svaki peer pokreće isti program.
Jedan peer "osluškuje" dolazne pozive (server uloga), drugi ga "zove"
unosom IP adrese (klijent uloga). Nakon uspostave veze, uloge više nisu
bitne — oba peer-a istovremeno šalju i primaju zvuk (full-duplex).

Koriste se **dva transportna protokola**, svaki za svoju namenu:

| Protokol | Namena                              | Zašto taj protokol                                                                 |
|----------|--------------------------------------|-------------------------------------------------------------------------------------|
| TCP      | Signalizacija (uspostava/prekid poziva) | Poruke moraju pouzdano stići - gubitak poruke "HELLO" znači da se poziv nikad ne uspostavi. |
| UDP      | Prenos zvuka tokom poziva            | Kod govora uživo bitnija je brzina od pouzdanosti - retransmisija izgubljenog paketa (TCP) unosi kašnjenje koje čini razgovor neupotrebljivim. Bolje je izgubljeni paket zvuka jednostavno preskočiti. |

Ovaj pristup je pojednostavljena verzija onoga što koriste pravi VoIP
sistemi: **SIP** (Session Initiation Protocol) za signalizaciju i **RTP**
(Real-time Transport Protocol) za sam prenos medija.


## 2. Protokol signalizacije (TCP)

Jednostavan tekstualni protokol, jedna poruka po liniji:

```
Pozivalac -> Pozvani  :  HELLO <mojUdpPort>
Pozvani   -> Pozivalac:  HELLO_ACK <mojUdpPort>

(TCP konekcija ostaje otvorena tokom celog poziva)

Bilo koja strana        :  BYE   (prekid poziva)
```

TCP konekcija se namerno ne zatvara nakon rukovanja, već ostaje otvorena
tokom celog poziva - koristi se i kao mehanizam za detekciju da je
sagovornik "živ". Ako aplikacija sagovornika padne ili se mreža prekine,
čitanje sa te konekcije (`readLine()`) baca izuzetak, što naša aplikacija
tumači kao kraj poziva i automatski čisti resurse.


## 3. Protokol za audio (UDP)

Format paketa (inspirisan RTP-om, ali mnogo pojednostavljen):

```
 0                   4                                   N
 +-------------------+-----------------------------------+
 |   redni broj (4B)  |          audio podaci             |
 +-------------------+-----------------------------------+
```

- **Redni broj** (4 bajta, int) - koristi se da bi primalac mogao da
  prepozna i odbaci paket koji je stigao van redosleda (zakasneo).
- **Audio format**: PCM, 16 kHz, 16-bit, mono, bez kompresije.
- **Veličina chunk-a**: 640 bajtova = 20ms zvuka
  (16000 uzoraka/s x 2 bajta x 0.02s), tako da ceo paket (644B) staje
  ispod tipičnog MTU-a (1500B) i ne dolazi do fragmentacije.

Primalac odbacuje pakete čiji je redni broj manji od poslednjeg
odsviranog - to je osnovna zaštita od kasno pristiglih paketa. Ovo
**nije** pravi jitter-buffer (ne radi reorder, samo drop), ali dovoljno
dobro demonstrira princip.


## 4. Struktura koda

```
src/
├── main/Main.java           Pokreće GUI (Swing Event Dispatch Thread)
├── view/Gui.java            Prozor i TCP signalizacija
│                            (uspostava poziva, prekid, nadzor konekcije)
└── audio/
    ├── Poziv.java           Drži jedan DatagramSocket, pokreće
    │                        AudioSender i AudioReceiver niti
    ├── AudioSender.java     Hvata zvuk sa mikrofona i šalje UDP pakete
    └── AudioReceiver.java   Prima UDP pakete i pušta ih na zvučnik
```

Svaki aktivan poziv koristi **3 niti** pored glavne GUI niti:
1. Nit koja nadgleda TCP konekciju (čeka BYE ili prekid veze)
2. `AudioSender` nit (mikrofon -> mreža)
3. `AudioReceiver` nit (mreža -> zvučnik)

Swing GUI ne sme da se blokira, pa operacije koje čekaju (accept, read,
čitanje mikrofona) rade u pozadinskim nitima.


## 5. Prevođenje i pokretanje

Iz korenskog foldera projekta:

```bash
javac -encoding UTF-8 -d out src/main/*.java src/audio/*.java src/view/*.java
java -cp out main.Main
```


## 6. Testiranje

### Na jednom računaru (dve instance)

Pokreni aplikaciju dva puta. Kod **druge** instance promeni portove da se
ne poklapaju sa prvom (npr. prva ostavi podrazumevano TCP 6000 / UDP
5000, druga postavi TCP 6001 / UDP 5001). Na drugoj instanci u polje "IP
sagovornika" upiši `127.0.0.1`, a u "TCP port" upiši `6000` (port prve
instance), pa klikni **Pozovi**. Prva instanca prethodno mora kliknuti
**Pokreni osluškivanje**.

Napomena: pošto obe instance koriste isti mikrofon/zvučnik na istom
računaru, može doći do eha - to je normalno i ne znači da nešto ne radi.

### Na dva računara u istoj mreži (pravi test)

1. Na oba računara pokreni aplikaciju sa podrazumevanim portovima.
2. Na računaru B klikni "Pokreni osluškivanje".
3. Na računaru A saznaj lokalnu IP adresu računara B (`ipconfig` na
   Windows-u / `ip addr` na Linuxu) i unesi je u polje "IP sagovornika",
   pa klikni "Pozovi".
4. Ako se ne poveže - proveri da firewall ne blokira TCP 6000 i UDP 5000.


## 7. Poznata ograničenja i moguća poboljšanja

Namerno pojednostavljeni delovi i pravci daljeg razvoja:

- **Nema NAT traversal-a** (STUN/TURN) - radi pouzdano samo unutar iste
  lokalne mreže ili uz ručno prosleđivanje portova (port forwarding).
- **Nema kompresije zvuka** - šalje se sirov PCM, što troši dosta
  propusnog opsega (~256 kbit/s). Pravi VoIP sistemi koriste kodeke
  (Opus, GSM, G.711...).
- **Nema enkripcije** - saobraćaj ide u čistom tekstu/binarno
  nešifrovano. Realno rešenje bi koristilo DTLS za UDP.
- **Jednostavna zaštita od gubitka paketa** - samo odbacivanje zakasnelih
  paketa, bez pravog jitter-buffera koji bi ih i reorganizovao.
- **Podržana su samo 2 učesnika** - proširenje na više učesnika (mesh ili
  SFU arhitektura) bio bi sledeći logičan korak.
