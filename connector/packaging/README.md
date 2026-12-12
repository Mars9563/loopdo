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

## On the server (not done yet)

Order matters: pushing `main` makes CI build the image and Argo CD apply `k8s/`, so the secret comes first.

1. Secret, on the server. The key is made there and never leaves it except into claude.ai, pasted by you.
   ```sh
   sudo sh -c 'umask 077; printf "LOOPDO_CONNECTOR_KEY=%s\nLOOPDO_CONNECTOR_USER=%s\nLOOPDO_CONNECTOR_WRITE=false\n" \
     "$(openssl rand -hex 32)" "<account id>" > /etc/loopdo/connector.env'
   sudo k3s kubectl -n loopdo create secret generic loopdo-connector-env --from-env-file=/etc/loopdo/connector.env
   ```
2. Push `main`. This also rebuilds and redeploys the API, because shared build files changed.
3. Make the new GHCR package `loopdo-connector` public (first push creates it private; the image holds no secrets).
4. Sign in on the laptop (`login`, above) into an empty folder. The pod will be restarting with "not signed in":
   copy `session.json` into its volume (`sudo k3s kubectl get pv` shows the folder), `chown 10001:10001`,
   `chmod 600`, delete the pod. Then delete the laptop's copy: one session must have one holder.
5. Check inside the server: `curl -s localhost:30085/health` gives `ok`.
6. Traefik: in `/data/coolify/proxy/dynamic/loopdo.yaml` add a router for ``Host(`loopdo.mrsdev.in`) && Path(`/mcp`)``
   with a higher priority than the API's router, the same entry point and certificate resolver as that one,
   a service pointing at port 30085, and this middleware (Anthropic's addresses only; check the current list at
   platform.claude.com/docs/en/api/ip-addresses):
   ```yaml
   middlewares:
     anthropic-only:
       ipAllowList:
         sourceRange: [160.79.104.0/21, 153.61.208.0/20]
   ```
7. Check from the laptop: `curl -s -o /dev/null -w '%{http_code}' -X POST https://loopdo.mrsdev.in/mcp` gives
   **403** (your address isn't Anthropic's). 401 would mean the address filter is not working.
8. claude.ai → Settings → Connectors → add custom connector, URL `https://loopdo.mrsdev.in/mcp`, header
   `Authorization: Bearer <key>`. Set the delete, stop and archive tools to "needs approval".
9. Read-only for a few days. Then `LOOPDO_CONNECTOR_WRITE=true` in the env file, recreate the secret, restart.

Record each step in the server knowledge base.

**Off:** remove the connector in claude.ai; or change the key (edit the env file, recreate the secret, restart);
or remove the Traefik router; or `replicas: 0` in `k8s/connector.yaml`.
**Undo:** remove the router, `k8s/connector.yaml`, the secret and the volume, `/etc/loopdo/connector.env`.
