# Threat model

## Games on the device, optional Nostr account

Games against the computer need no network. Network traffic comes from a Nostr account signed in through a remote signer and from tables played with other people.

| What is protected | Risk | Measure | What stays uncovered |
|---|---|---|---|
| Local game data | read by other apps | app-private storage (Android sandbox) | rooted or unlocked device |
| System backup | data copied to the vendor's cloud | `allowBackup` on for games and statistics; the account and online-table files are excluded from cloud backup and device transfer | games and statistics do leave the device |
| Importing a file | malicious or huge file | format and version checked, 8 MB limit, single transaction; imported actions go through the rules again | a valid file can insert made-up statistics on one's own device |
| Private key pasted by the user | theft of the whole account | offered last and marked as not recommended; sealed with a Keystore AES-GCM key; never logged or shown again; field masked, not saved in the activity state | the key passed through the keyboard and perhaps the clipboard; code running as the app, or a rooted device, can ask the Keystore to open it |
| Bunker session | someone else uses the session, or answers for the signer | the client key is sealed; requests and answers NIP-44 encrypted; an answer counts only if signed by the signer, addressed to this app and carrying the request id; a signed event must be exactly the one asked for; sign-out sends `logout` and forgets the key | relays see who talks to whom, and when |
| Signer app | a hostile app registers as a signer | the person picks it; signatures are verified and events are rebuilt from our own draft | a hostile signer app already holds whatever key was given to it |
| Input from relays | malformed or huge data | `wss://` only, no clear-text traffic; frame size and JSON nesting bounded; event ids and signatures verified before use | a relay can drop or delay messages |
| Supply chain | compromised dependency | few dependencies, pinned versions, wrapper checksum | no verification of Gradle dependencies (to be added) |
| Fairness against the computer | the AI "cheats" | the AI receives only the observation; automated test | the user must trust the installed build (reproducible builds: to do) |

The seed of the deals is in the local database: whoever has access to the app's data can predict the cards. Against the computer that is not a security problem.

## Tables with other people, draft 2

Specification: [`protocol/card-game-protocol.md`](protocol/card-game-protocol.md). The first mode has a **trusted dealer host**, to be declared as such to whoever joins.

Who may attack: the host, another guest, a stranger who knows a public key or an invite, a relay, an observer of the network.

| Threat | Measure | What stays uncovered |
|---|---|---|
| The host looks at the cards, or deals what suits it | none: the host is trusted | **everything the host can see or choose**. A deck commitment would catch a deck changed after dealing, not an unfair shuffle |
| A guest tries to see another's cards | a guest receives only `observe(state, its seat)`, encrypted to its session key | colluding players can tell each other their cards by other means |
| A guest moves out of turn, as another seat, or deals | host checks seat, turn and rules; deals are only its own | — |
| A stranger joins | the invite's secret; a claim signed by an account; the host sees names and keys in the waiting room before starting | whoever gets the invite can take a free seat; the host can remove them before the start, and that account stays out, but a new account can try again |
| Impersonating a player or the host | claims bind session key, table and host; messages are signed; guests listen only to the host key of the invite | the invite itself must reach the guest unaltered |
| Replaying messages or claims | event ids remembered; `seq` and action ids; claims name one session key, and a guest's expires after 15 minutes | — |
| A relay reads | NIP-44 between session keys; account keys never appear | relays see which session keys talk, when and how much; IP addresses link them to a person; NIP-44 has no forward secrecy |
| A relay keeps the messages | nothing that depends on it not doing so: they are encrypted and the keys last one table | several public relays keep ephemeral events for a while and give them to anyone who asks for the kind, so session keys, times and sizes are not private to the relay |
| A relay drops, delays, reorders or invents | whole states, repeats, `sync`, several relays; signatures verified | if every relay of the table misbehaves, there is no game |
| Flooding | sizes and nesting bounded; only seated keys are heard beyond `join` | no rate limit: whoever knows the host's session key can make it spend time verifying |
| The host goes away | the host can carry on after its app was closed; guests wait | a lost or broken host phone loses the table |
| A table drains the host's battery | the wake lock lapses after 15 minutes with nothing happening; the notification says the table is open; swiping the app away ends it | guests who keep moving keep the host awake until the host closes the table |
| What the host keeps on disk | the table (deck included) is sealed with a Keystore key and kept out of backups; removed when the table is closed or left | code running as the app, or a rooted device, can open it |
| A hostile host crashes a guest | states that name impossible seats or another seat's view are ignored; sizes and nesting bounded | other malformed observations could still be shown wrongly |
| An invite opened from a web page or message (`circolo40://join`) | the app shows it in the join field and does nothing until the person taps | the person can still be talked into joining a stranger's table |
| Names | cut to 24 characters, control and direction-changing characters removed | anyone can use anyone's name: only the key shown next to it identifies |
| Cheating with a modified app | the host validates; guests never hold others' cards | a modified **host** app defeats everything; a computer playing for a person cannot be detected |

No "trustless" mode will be declared available until it exists, tested and reviewed. The protocol has not had an outside review.
