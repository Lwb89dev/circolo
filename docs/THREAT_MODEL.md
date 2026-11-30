# Modello delle minacce

## Oggi: app solo offline

Il multiplayer **non è implementato**. L'app non ha il permesso di accedere a Internet.

| Cosa si protegge | Rischio | Misura | Resta scoperto |
|---|---|---|---|
| Dati di gioco locali | lettura da altre app | archivio privato dell'app (sandbox Android) | dispositivo con root o sbloccato |
| Backup di sistema | copia dei dati nel cloud del produttore | nessun dato sensibile: solo partite e statistiche; `allowBackup` attivo | se in futuro ci saranno chiavi, andranno escluse |
| Importazione di un file | file malevolo o enorme | formato e versione verificati, limite di 8 MB, transazione unica; le azioni importate ripassano dalle regole | un file valido può inserire statistiche inventate sul proprio dispositivo |
| Catena di fornitura | dipendenza compromessa | poche dipendenze, versioni fissate, checksum del wrapper | nessuna verifica delle dipendenze Gradle (da aggiungere) |
| Equità contro il computer | l'IA «bara» | l'IA riceve solo l'osservazione; test automatico | l'utente deve fidarsi della build installata (build riproducibili: da fare) |

Il seme delle smazzate è nel database locale: chi ha accesso ai dati dell'app può prevedere le carte. Contro il computer non è un problema di sicurezza.

## Domani: multiplayer (progetto, non ancora codice)

Punti fermi da cui partire, ripresi dai requisiti:

- la prima modalità sarà con **host mazziere fidato**, dichiarata come tale: l'host vede tutte le carte;
- un impegno crittografico sul mazzo (per esempio un albero di Merkle) dimostra che l'host non l'ha cambiato dopo, **non** che l'abbia mescolato onestamente;
- carte private cifrate per il solo destinatario; nessuna chiave unica di tavolo per informazioni private;
- ogni azione remota passa dalle stesse regole di quelle locali;
- ordinamento con numeri di sequenza e hash dello stato, non con i timestamp;
- i relay vedono metadati (chi parla con chi, quando, quanto): nessuna promessa di anonimato;
- chiavi di sessione effimere con ambito limitato, e mai `nsec` in log o database in chiaro.

La modalità «trustless» non sarà dichiarata disponibile finché non esisterà, testata e revisionata. Il modello completo va scritto insieme al protocollo.
