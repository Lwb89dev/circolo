# Multiplayer protocol

**Status: not designed.** No *event kind* has been assigned or chosen, and the NIP research required before defining any has not been done yet. This file only collects constraints, so that the current engine does not stand in their way.

## What the code already provides

- Actions are serialisable and go through the rules (`GameRules.apply`).
- Shuffling is separate from the rules (`DeckAuthority`): a host will be able to supply an order generated with a cryptographic generator.
- Every game defines what a seat may see (`observe`): the basis for deciding what to send to whom.
- Every game records the version of its rule set (`rulesId`).

## To do before writing network code

1. Read NIP-01, 11, 17, 19, 42, 44, 46, 55, 59, 65 and the registry of *kinds*; look for existing game protocols.
2. Check which relays accept encrypted ephemeral events.
3. Write the proposal in `docs/protocol/card-game-protocol.md` (message format, canonical serialisation, sessions, recovery, test vectors).
4. Write the full threat model.
5. Build a local relay for testing **before** integrating with public ones.

No proposal or request is published to external registries without the owner's approval.
