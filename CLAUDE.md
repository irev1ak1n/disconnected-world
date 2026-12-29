# Disconnected World: testing rules

## No graphical programs, ever

- Never launch a Minecraft client, the Minecraft launcher, `runClient`, or any other window or graphical program.
  The owner does all graphical and visual gameplay testing.
- Never use the primary `.minecraft` folder or its `mods` folder for automated work. Do not change them.
- Automated testing uses only:
  - dedicated Fabric servers started with `nogui` and `-Djava.awt.headless=true` (see `tools/mcserver.py`),
  - headless protocol bots (Mineflayer, MCProtocolLib) from `tools/botclient.py`,
  - server commands and inspection of saved worlds (`tools/anvil.py`, `tools/render_world.py`).
- Previews drawn from saved chunks must be labelled as renders, never as in-game screenshots.

## Isolation

- Every test server lives in its own folder under `test-servers/`, with its own port.
  Its `mods` folder holds only Fabric API and the matching Disconnected World jar (the server script refuses to start otherwise).
- Use the Java version that matches the Minecraft version (`targets.json` / `versions.json`).
- Stop only processes this project started, by process id. Other projects run on the same machine.
- Keep concurrent Gradle builds and Minecraft servers low; check free RAM first.

## Git

- Commit finished work automatically with short, natural messages. No AI attribution.
- Never publish a release or upload anything without the owner's approval.
