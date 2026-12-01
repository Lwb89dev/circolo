# Card tables over Nostr — protocol, draft 2

**Status: a proposal of this project, not a NIP.** It is implemented in `core/multiplayer` and used by the app's online tables (`features/online`). It is tested against relays that live in memory and, with a program, was tried on public relays (see "Relays" below). **It has not yet been played between two phones over mobile networks.** Nothing about it has been published to any external registry.

Draft 2 adds to draft 1: names, events, computers in empty seats, absence, rematches and the carrying on of a table by a restarted host. The envelope version is still 1: draft 1 was never released.

## What it is for

A few people who already agreed to play (they exchanged an invite out of band) play one table. One of them, the **host**, runs the rules and deals. The others, the **guests**, send what they want to do and receive what they are allowed to see.

## Trust model

**The host is a trusted dealer and sees every card.** The app must say so to whoever joins. A guest is protected from the other guests and from outsiders, not from the host. Nothing in this draft shows that the host shuffled fairly or did not look. See "Not in this draft".

## What was looked at

NIP-01, 11, 17, 19, 42, 44, 46, 55, 59, 65, the NIP list of kinds and the [registry of kinds](https://github.com/nostr-protocol/registry-of-kinds) (read on 2026-12-01).

- No NIP covers a live card game or a game with hidden information. NIP-64 stores finished chess games; other game protocols found are about chess, where everything is public.
- NIP-59 offers the ephemeral gift wrap (kind 21059), which names real-time gaming as a use. It was not chosen: it hides the sender behind a one-time key, but here the sender is already a key made for one table and linked to no account in clear, and some relays ask NIP-42 authentication for gift wraps. It costs two more layers of encryption and signature per message. This can be revisited.
- What a relay declares (NIP-11) says little about whether it passes these messages on: it has to be tried.

## Keys

| Key | Made | Signs |
|---|---|---|
| Account key | the person's Nostr identity, possibly inside Amber or a bunker | one **seat claim** per table, nothing else |
| Session key | new for every table, by every participant | the messages; it is also the NIP-44 key |

So a signer app is asked once per table, relays never see an account key, and a leaked session key exposes one table.

## Kinds

| Kind | Name | On relays |
|---|---|---|
| 24040 | Seat claim | **never**: it travels inside encrypted messages |
| 24041 | Table message | ephemeral kind: relays are not meant to keep it, several do for a while |

Neither number appears in the registry. They are provisional.

## Relays

A client publishes every message to all the table's relays and takes the first copy that arrives. The defaults, chosen by trying 46 public relays ([measurements](../benchmarks/relays-2026-12-01.txt)):

- `wss://relay.snort.social`
- `wss://purplerelay.com`
- `wss://relay.ditto.pub`
- `wss://nostr.sathoarder.com`

With the four together, a move at a table of seven was seen by everybody in 166 ms (median). What the trials showed, and a client has to live with:

- **Several relays keep ephemeral events** and hand them to whoever subscribes later (of the defaults, `purplerelay.com` and `nostr.sathoarder.com`). The content stays encrypted, but anyone can ask for kind 24041 and see session keys, times and sizes. After a reconnection a client can get old messages again: it already has to ignore them.
- **A wrong clock matters.** Those same two refuse an event dated two minutes in the past; `relay.snort.social` and `relay.ditto.pub` accept it. A phone with a slow clock plays through half of the relays.
- **Relays limit how much one address publishes**, some with penalties that outlast the game. A host sends one message per guest for every move.
- Relays change: these are observations of one day, from one place.

## Invite

```
circolo40://join?host=<host session pubkey, hex>&table=<32 hex>&secret=<32 hex>&rules=<rules id>&relay=<wss URL>[&relay=…]
```

Values are percent-encoded. Up to 4 relays, `wss://` only. Whoever holds the link can ask for a free seat, so it is as private as the way it was sent. `rules` is the identifier of the rule set (for example `briscola/1`).

## Seat claim

An event signed by the account key:

- `kind` 24040, empty `content`;
- tags `["table", <table>]`, `["host", <host session pubkey>]`, `["session", <the claimer's session pubkey>]`.

It says: "this session key is me, at this table of this host". It is accepted only if the signature is valid, all three tags match and the `session` tag is the key that sent the message carrying it. A host also requires a guest's `created_at` to be within 15 minutes of its clock. The host sends its own claim too, with `session` equal to `host`, so guests know whose table it is; that one is made when the table opens and does not expire, since it names the host key the invite already points to.

## Table message

- `kind` 24041, signed by the sender's session key;
- one tag, `["p", <recipient session pubkey>]`;
- `content`: NIP-44 (version 2) from the sender's session key to the recipient's, of the JSON envelope
  `{"v":1,"table":"<table>","body":{"type":"…",…}}`.

A receiver drops a message unless the kind, the `p` tag, the signature, the envelope version and the table id are right, and the sender is a key it expects (a guest only listens to the host's session key; a host accepts only `join` from a key it does not know).

### Guest to host

| `type` | Fields | Meaning |
|---|---|---|
| `join` | `claim` (the event as a JSON string), `secret`, `name` (optional) | take a seat, or take back one's own |
| `action` | `id` (random), `match`, `seq`, `action` | do this; decided looking at state `seq` of game `match` |
| `sync` | — | send me the current state again |
| `leave` | — | I am leaving |

### Host to guest

| `type` | Fields | Meaning |
|---|---|---|
| `lobby` | `seat`, `rules`, `seats`, `host` (claim), `players`, `names`, `bots` | you are seated; the game has not started |
| `state` | `seat`, `match`, `seq`, `observation`, `turn`, `over`, `by`, `events`, `host`, `players`, `names`, `bots`, `away`, `answers` | what you may see after `seq` actions of game `match` |
| `rejected` | `id`, `code` | action `id` was not done |
| `refused` | `reason`: `secret`, `claim`, `full`, `started`, `removed` | no seat for you; `removed` may also take a seat away before the start |
| `closed` | — | the table is over |

`players` lists the account public key of each seat, or `null`; `names` what each asked to be called (at most 24 characters, control and direction-changing characters removed); `bots` the seats the computer plays; `away` the seats not heard from for 45 seconds.

`action`, `observation` and `events` are the game's own serialisation (the same the app saves), opaque to this layer. `events` says what the last action did, so that the guest can show it, and `by` who made it (`null` for a deal). **Events go to every seat, so a game's events must only say what everybody at the table may know**; the eight games of the app were checked for this. The action itself is never sent to others: a card change names the cards thrown away.

A guest ignores a state that does not hold together: a seat, turn or `by` that does not exist, an observation of another seat, more than seven players.

## Playing

- **Computers.** The host may give a free seat to the computer before the start; a person who arrives takes such a seat back if no other is free. Computers run on the host and see only their seat.
- **Absence.** Guests speak at least every twenty seconds. A seat silent for 45 seconds is marked `away`; the host may let the computer stand in, and the seat returns to its player at their next message.
- **Removal.** Before the start the host may take a seat away; that account is not seated again at this table.
- **Rematch.** Only the host deals another game: `match` grows by one and `seq` starts again.
- **A restarted host** keeps its session key, table id, secret, seats and action log (encrypted on the device) and carries the table on; the guests need to do nothing.

## Order and rules

- `seq` is the number of actions applied since the start, deals included. Time stamps decide nothing.
- A host does an action only if: the sender holds a seat; `seq` is current; the action decodes; its `seat` field is the sender's seat; it is the sender's turn; and the **same rules as in a local game** accept it. Deals are the host's own and can never come from a guest.
- The host shuffles with a cryptographically secure generator.
- Rejection codes: `stale`, `malformed`, `not-your-turn`, or the code of the rules.

In `EveryGameTest` (Scopa, Tressette, Sette e Mezzo, Scala Quaranta, Burraco and both pokers, up to seven seats) the largest `content` was under 14 000 characters, far from the 128 KB the relays above accept and from NIP-44's 65 535 bytes of clear text.

## Sessions and recovery

Relays may drop, delay, reorder and repeat messages; a client publishes to all the table's relays and drops events it has already seen.

- A state is always sent whole, never as a difference: a lost message is made up by any later one.
- A guest keeps repeating `join` or `action` (as new events) until answered.
- A guest that has heard nothing for a while sends `sync`.
- An `action` whose `id` was already applied is not applied again: the host just answers with the state.
- A guest ignores a state older than the one it has.
- A guest that lost its session key (app restarted) joins again with a new claim by the same account: the host moves the seat to the new key.
- A guest that has heard nothing for a while also repeats `join`; the host accepts an old claim only from the key that already sits, and never lets an older `join` replace the key given by a newer one.
- If the host goes away, guests wait. A host whose app was closed can carry the table on; one whose phone is lost cannot.

## Test vectors

Secret keys are given in clear: they are for tests only. Signatures use all-zero auxiliary randomness and encryption an all-zero nonce, which a real client must never do. `core/multiplayer`'s tests reproduce these values and check that they are the ones written here.

| | |
|---|---|
| account secret key | `0000000000000000000000000000000000000000000000000000000000000005` |
| guest session secret key | `0000000000000000000000000000000000000000000000000000000000000006` |
| host session secret key | `0000000000000000000000000000000000000000000000000000000000000007` |
| table | `000102030405060708090a0b0c0d0e0f` |
| `created_at` | `1800000000` |

Seat claim of the guest:

```
account pubkey  2f8bde4d1a07209355b4a7250a5c5128e88b84bddc619ab7cba8d569b240efe4
session pubkey  fff97bd5755eeea420453a14355235d382f6472f8568a18b2f057a1460297556
host pubkey     5cbdf0646e5db4eaa398f365f2ea7a0e3d419b7e0330e39ce92bddedcac4f9bc
id              d62b56e0216c32ed495b93f555611ef6c2e9e92e9d27fd18965fb37cdc7e114b
sig             1b831010ed0f5f1b10fbe868e5653907b692d306d4293735a4b9365e03dacee58cbd7ebf808cd0efcdc7b5081897b8bd16a018edf8d4e1a59f3624a3a9b2a530
```

A `sync` message from the guest session to the host session:

```
envelope  {"v":1,"table":"000102030405060708090a0b0c0d0e0f","body":{"type":"sync"}}
content   AgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAq+F3bmvr4rJo+dnS0gmTjD4t+oq9gpFPe369rn8hsMbQH4DHkNbMXhD8bfSOip3pEC4mBYWjAlngIprBl0ri7Yah3Xo06BvoTXcDJcuJD5YbDGAPXsQAEyls0P5+xuHlEBQWHqspTAil4+8mbNH8ODyKijD4j0UOffnZPPSUtGqnlQ==
id        33de2acf0a15410030b047286a4a5fd62943ae5501dadae6b4a71ac8f61d9393
```

## Not in this draft

- **Deck commitment.** The host should commit to each shuffled deck (for instance a Merkle tree over the positions) and reveal what each player saw, so that a deck changed afterwards is caught. It would still not show that the shuffle was fair.
- A shuffle that needs no trusted dealer.
- Surviving the loss of the host's phone.
- Finding opponents: there are no public lobbies and no announcements, only invites.
- NIP-42 authentication: relays that require it will not work.
- Telling the user that the phone's clock is wrong, when relays refuse its messages for it.
- Protection against flooding of a host whose session key is known.
- Spectators, chat.
- Keeping a host's connections alive while its app is in the background: the host has to stay on screen or come back.
