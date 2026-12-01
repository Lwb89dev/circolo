# Threat model

## Today: offline-only app

Multiplayer is **not implemented**. The app has no permission to access the Internet.

| What is protected | Risk | Measure | What stays uncovered |
|---|---|---|---|
| Local game data | read by other apps | app-private storage (Android sandbox) | rooted or unlocked device |
| System backup | data copied to the vendor's cloud | no sensitive data: only games and statistics; `allowBackup` on | if keys appear in the future, they must be excluded |
| Importing a file | malicious or huge file | format and version checked, 8 MB limit, single transaction; imported actions go through the rules again | a valid file can insert made-up statistics on one's own device |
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
