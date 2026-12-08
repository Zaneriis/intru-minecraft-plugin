#!/usr/bin/env bash
# Démarre un vrai serveur Paper avec le plugin, y connecte de vrais clients (bots Mineflayer) et joue les
# scénarios de bots/scenarios. Échoue si un scénario échoue ou si le plugin logue une erreur.
#
# Mineflayer ne parle pas encore le protocole 26.3 : les bots se connectent en 26.1 et ViaVersion + ViaBackwards
# (installés sur le serveur de test seulement) traduisent. Voir bots/README.md.
#
# Usage : scripts/bots-test.sh <chemin du jar du plugin> [version de Minecraft]
# Variables : PAPER_BUILD, RUN_DIR, TIMEOUT, SCENARIO (filtre), GITHUB_TOKEN (téléchargement de ViaVersion)
set -euo pipefail

PLUGIN_JAR="$(realpath "$1")"
MC_VERSION="${2:-26.3}"
PAPER_BUILD="${PAPER_BUILD:-205}"
RUN_DIR="${RUN_DIR:-run-bots}"
TIMEOUT="${TIMEOUT:-240}"
BOT_MC_VERSION="${BOT_MC_VERSION:-26.1}"
UA="intru-plugin-ci/1.0 (github actions bot scenarios)"
ROOT="$(pwd)"

mkdir -p "$RUN_DIR/plugins"
cd "$RUN_DIR"

if [[ ! -f paper.jar ]]; then
  echo "Recherche du build Paper $MC_VERSION #$PAPER_BUILD…"
  URL=$(curl -fsSL -H "User-Agent: $UA" \
    "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/$PAPER_BUILD" \
    | jq -r '.downloads."server:default".url')
  curl -fsSL -H "User-Agent: $UA" -o paper.jar "$URL"
fi

# ---- ViaVersion et ViaBackwards (dernières versions publiées) -------------------------------------
fetch_via() {
  local name="$1" out="plugins/$1.jar" auth=()
  [[ -n "${GITHUB_TOKEN:-}" ]] && auth=(-H "Authorization: Bearer $GITHUB_TOKEN")
  local url
  url=$(curl -fsSL "${auth[@]}" -H "User-Agent: $UA" "https://api.github.com/repos/ViaVersion/$name/releases/latest" \
    | jq -r --arg n "$name" '[.assets[] | select(.name | test("^" + $n + "-[0-9][^/]*\\.jar$") and (test("sources|javadoc") | not))][0].browser_download_url // empty') || true
  if [[ -z "$url" ]]; then
    echo "Pas de jar $name sur GitHub, essai sur Hangar…"
    local ver
    ver=$(curl -fsSL -H "User-Agent: $UA" "https://hangar.papermc.io/api/v1/projects/$name/latestrelease")
    url="https://hangar.papermc.io/api/v1/projects/$name/versions/$ver/PAPER/download"
  fi
  echo "Téléchargement de $name : $url"
  curl -fsSL -H "User-Agent: $UA" -o "$out" "$url"
}
fetch_via ViaVersion
fetch_via ViaBackwards

cp "$PLUGIN_JAR" plugins/
echo "eula=true" > eula.txt
cat > server.properties <<PROPS
online-mode=false
enforce-secure-profile=false
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
server-port=25565
white-list=false
enforce-whitelist=false
difficulty=peaceful
spawn-monsters=false
view-distance=6
simulation-distance=4
player-idle-timeout=0
max-tick-time=-1
PROPS
node "$ROOT/bots/prepare.js" "$PWD"

rm -f server.log
mkfifo console.in 2>/dev/null || true
exec 3<>console.in
java -Xmx2G -jar paper.jar --nogui < console.in > server.log 2>&1 &
PID=$!
trap 'kill "$PID" 2>/dev/null || true' EXIT

started=0
for ((i = 0; i < TIMEOUT; i++)); do
  if grep -q 'Done (' server.log; then started=1; break; fi
  if ! kill -0 "$PID" 2>/dev/null; then break; fi
  sleep 1
done

bots_status=1
if [[ $started -eq 1 ]]; then
  sleep 2
  echo "===== Scénarios de bots ====="
  set +e
  (cd "$ROOT/bots" && BOT_MC_VERSION="$BOT_MC_VERSION" timeout 900 node run.js)
  bots_status=$?
  set -e
  echo "stop" >&3
  for ((i = 0; i < 60; i++)); do
    kill -0 "$PID" 2>/dev/null || break
    sleep 1
  done
fi
if kill -0 "$PID" 2>/dev/null; then
  echo "::warning::Le serveur ne s'est pas arrêté, arrêt forcé"
  kill "$PID" 2>/dev/null || true
  sleep 3
  kill -9 "$PID" 2>/dev/null || true
fi
wait "$PID" 2>/dev/null || true
exec 3>&-

echo "----- server.log (fin) -----"
tail -n 200 server.log
echo "----------------------------"

fail=0
if [[ $started -ne 1 ]]; then echo "::error::Le serveur n'a pas fini de démarrer en ${TIMEOUT}s"; fail=1; fi
if [[ $bots_status -ne 0 ]]; then echo "::error::Des scénarios de bots ont échoué"; fail=1; fi
if ! grep -q "L'intrus est prêt\." server.log; then echo "::error::Le plugin Intrus ne s'est pas activé"; fail=1; fi
if grep -Eq 'Error occurred while enabling Intrus|\[Intrus\].*(Exception|ERROR|SEVERE)|Intrus.*(ERROR|SEVERE)' server.log; then
  echo "::error::Erreur du plugin Intrus dans les logs"; fail=1
fi
if grep -Eq 'Exception' server.log && grep -A5 'Exception' server.log | grep -q 'com\.intrus'; then
  echo "::error::Exception venant de com.intrus dans les logs"; fail=1
fi
exit $fail
