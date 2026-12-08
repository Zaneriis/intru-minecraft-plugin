#!/usr/bin/env bash
# Démarre un vrai serveur Paper avec le plugin, attend la fin du chargement puis l'arrête.
# Échoue si le plugin ne s'active pas ou si le serveur logue une erreur venant du plugin.
# Usage : scripts/smoke-test.sh <chemin du jar du plugin> [version de Minecraft]
set -euo pipefail

PLUGIN_JAR="$(realpath "$1")"
MC_VERSION="${2:-26.3}"
RUN_DIR="${RUN_DIR:-run}"
TIMEOUT="${TIMEOUT:-240}"
UA="intru-plugin-ci/1.0 (github actions smoke test)"

mkdir -p "$RUN_DIR/plugins"
cd "$RUN_DIR"

if [[ ! -f paper.jar ]]; then
  echo "Recherche du dernier build Paper $MC_VERSION…"
  URL=$(curl -fsSL -H "User-Agent: $UA" \
    "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/latest" \
    | jq -r '.downloads."server:default".url')
  echo "Téléchargement de $URL"
  curl -fsSL -H "User-Agent: $UA" -o paper.jar "$URL"
fi

cp "$PLUGIN_JAR" plugins/
echo "eula=true" > eula.txt
cat > server.properties <<PROPS
online-mode=false
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
server-port=25565
PROPS

rm -f server.log
mkfifo console.in 2>/dev/null || true
# Garde la FIFO ouverte en écriture pour que le serveur ne reçoive pas EOF.
exec 3<>console.in
java -Xmx2G -jar paper.jar --nogui < console.in > server.log 2>&1 &
PID=$!

started=0
for ((i = 0; i < TIMEOUT; i++)); do
  if grep -q 'Done (' server.log; then started=1; break; fi
  if ! kill -0 "$PID" 2>/dev/null; then break; fi
  sleep 1
done

if [[ $started -eq 1 ]]; then
  sleep 3
  echo "stop" >&3
fi
wait "$PID" || true
exec 3>&-

echo "----- server.log -----"
cat server.log
echo "----------------------"

fail=0
if [[ $started -ne 1 ]]; then echo "::error::Le serveur n'a pas fini de démarrer en ${TIMEOUT}s"; fail=1; fi
if ! grep -q '\[Intrus\] Enabling Intrus' server.log; then echo "::error::Le plugin Intrus ne s'est pas activé"; fail=1; fi
if grep -Eq 'Error occurred while enabling Intrus|Could not load .*Intrus|\[Intrus\].*(Exception|ERROR)' server.log; then
  echo "::error::Erreur du plugin Intrus au démarrage"; fail=1
fi
if grep -Eq 'Exception' server.log && grep -A5 'Exception' server.log | grep -q 'com\.intrus'; then
  echo "::error::Exception venant de com.intrus dans les logs"; fail=1
fi
exit $fail
