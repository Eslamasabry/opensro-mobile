# Third-Party Notices

OpenSRO Mobile incorporates protocol definitions, specifications, and static offline game data derived from the following open-source projects:

1. **OpenSRO (`opensro-dev/opensro`)**
   - License: GNU Affero General Public License v3.0 or later (`AGPL-3.0-or-later`)
   - Usage: Protocol handshake (`OpHello`, `OpWelcome`, `OpEnterWorld`, `OpStreamAck`), HTTP title/agent REST endpoints, and binary packet framing/opcode specifications referenced for clean-room Kotlin implementation in `:core:protocol`.

2. **NIX OpenSRO Bot (`nixxane/opensro-bot-lean`)**
   - License: GNU General Public License v2.0 or later (`GPL-2.0-or-later`)
   - Usage: Precompiled offline `NVL1` navigation graph binaries (`app/src/main/assets/worlddata/nav/nav*.bin`, `nav_index.json`), town coordinates (`towns.json`), teleport/ferry link graph (`travel.json`), and hunting spot catalog (`spots.json`).
