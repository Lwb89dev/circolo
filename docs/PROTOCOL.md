# Multiplayer protocol

**Status: second draft, playable in the app; not yet tried between two phones over mobile networks.** The specification is [`protocol/card-game-protocol.md`](protocol/card-game-protocol.md); the code is `core/multiplayer`.

| Step required before playing online | State |
|---|---|
| Read the relevant NIPs and the registry of kinds, look for game protocols | done (2026-12-01) |
| Write the proposal: messages, sessions, recovery, test vectors | done, draft 2 |
| Threat model | done, in [THREAT_MODEL.md](THREAT_MODEL.md) |
| A local relay for testing before public ones | done: in memory (`InMemoryRelay`) |
| Check which public relays pass on the encrypted ephemeral events | done (2026-12-01): four chosen as defaults, see [the measurements](benchmarks/relays-2026-12-01.txt) |
| Screens: create a table, invite, join, play, take up again | done (`features/online`) |
| Two phones over mobile networks, with Amber or a bunker | **not done** |
| Deck commitment | not done |

## What the engine gives

- Actions are serialisable and go through the rules (`GameRules.apply`).
- Shuffling is separate from the rules (`DeckAuthority`): the host uses a cryptographically secure one.
- Every game defines what a seat may see (`observe`): that, and nothing else, is what a guest receives.
- Every game records the version of its rule set (`rulesId`), which the invite names.

No proposal or request is published to external registries without the owner's approval.
