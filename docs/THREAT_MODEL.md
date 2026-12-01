# Threat model

## Today: games on the device, optional Nostr account

Multiplayer is **not implemented**. The only network traffic is that of a Nostr account signed in through a remote signer.

| What is protected | Risk | Measure | What stays uncovered |
|---|---|---|---|
| Local game data | read by other apps | app-private storage (Android sandbox) | rooted or unlocked device |
| System backup | data copied to the vendor's cloud | `allowBackup` on for games and statistics; the account file is excluded from cloud backup and device transfer | games and statistics do leave the device |
| Importing a file | malicious or huge file | format and version checked, 8 MB limit, single transaction; imported actions go through the rules again | a valid file can insert made-up statistics on one's own device |
| Private key pasted by the user | theft of the whole account | offered last and marked as not recommended; sealed with a Keystore AES-GCM key; never logged or shown again; field masked, not saved in the activity state | the key passed through the keyboard and perhaps the clipboard; code running as the app, or a rooted device, can ask the Keystore to open it |
| Bunker session | someone else uses the session, or answers for the signer | the client key is sealed; requests and answers NIP-44 encrypted; an answer counts only if signed by the signer, addressed to this app and carrying the request id; a signed event must be exactly the one asked for; sign-out sends `logout` and forgets the key | relays see who talks to whom, and when |
| Signer app | a hostile app registers as a signer | the person picks it; signatures are verified and events are rebuilt from our own draft | a hostile signer app already holds whatever key was given to it |
| Input from relays | malformed or huge data | `wss://` only, no clear-text traffic; frame size and JSON nesting bounded; event ids and signatures verified before use | a relay can drop or delay messages |
| Supply chain | compromised dependency | few dependencies, pinned versions, wrapper checksum | no verification of Gradle dependencies (to be added) |
| Fairness against the computer | the AI "cheats" | the AI receives only the observation; automated test | the user must trust the installed build (reproducible builds: to do) |

The seed of the deals is in the local database: whoever has access to the app's data can predict the cards. Against the computer that is not a security problem.

## Tomorrow: multiplayer (design, not code yet)

Fixed points to start from, taken from the requirements:

- the first mode will have a **trusted dealer host**, declared as such: the host sees all the cards;
- a cryptographic commitment to the deck (for instance a Merkle tree) shows that the host did not change it afterwards, **not** that it was shuffled honestly;
- private cards encrypted for the recipient only; no single table key for private information;
- every remote action goes through the same rules as local ones;
- ordering by sequence numbers and state hashes, not by timestamps;
- relays see metadata (who talks to whom, when, how much): no promise of anonymity;
- ephemeral session keys with limited scope, and never an `nsec` in logs or in a clear-text database.

A "trustless" mode will not be declared available until it exists, tested and reviewed. The full model is to be written together with the protocol.
