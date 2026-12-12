# loopdo_ connector

Lets Claude read your tasks, habits and stats, and (when turned on) add and change them. It can never tick
anything and can't see the journal. Speaks MCP over HTTP at `/mcp`, behind a key.

## Run it on the laptop

```sh
export JAVA_HOME=/opt/android-studio/jbr
./gradlew :connector:installDist
export LOOPDO_CONNECTOR_DATA=~/.local/share/loopdo-connector
connector/build/install/connector/bin/connector login google     # or: login password
# prints LOOPDO_CONNECTOR_USER=<your account id>
export LOOPDO_CONNECTOR_USER=<that id>
export LOOPDO_CONNECTOR_KEY=$(openssl rand -hex 32)              # keep it; it is the only lock on the door
connector/build/install/connector/bin/connector serve            # http://127.0.0.1:8765/mcp
```

## Settings

| variable | meaning |
|---|---|
| `LOOPDO_CONNECTOR_DATA` | folder for the session, the local copy and the change log. Private to you |
| `LOOPDO_CONNECTOR_KEY` | 32+ characters; clients send `Authorization: Bearer <key>` |
| `LOOPDO_CONNECTOR_USER` | the only account it will serve |
| `LOOPDO_CONNECTOR_WRITE` | `true` adds the editing tools. Anything else: reading only |
| `LOOPDO_CONNECTOR_HOSTS` | `Host` names accepted on `/mcp`. Default: localhost only |
| `HOST`, `PORT` | default `127.0.0.1`, `8765` |

What it changed, and what was there before, is in `$LOOPDO_CONNECTOR_DATA/changes.jsonl`.
