#!/usr/bin/env bash
# Démarre un vrai serveur Paper avec le plugin, attend la fin du chargement puis l'arrête.
# Échoue si le plugin ne s'active pas ou si le serveur logue une erreur venant du plugin.
# Usage : scripts/smoke-test.sh <chemin du jar du plugin> [version de Minecraft]
set -euo pipefail

PLUGIN_JAR="$(realpath "$1")"
MC_VERSION="${2:-26.3}"
PAPER_BUILD="${PAPER_BUILD:-205}" # build épinglé, le même que paper-api dans pom.xml
RUN_DIR="${RUN_DIR:-run}"
TIMEOUT="${TIMEOUT:-240}"
UA="intru-plugin-ci/1.0 (github actions smoke test)"

mkdir -p "$RUN_DIR/plugins"
cd "$RUN_DIR"

if [[ ! -f paper.jar ]]; then
  echo "Recherche du build Paper $MC_VERSION #$PAPER_BUILD…"
  URL=$(curl -fsSL -H "User-Agent: $UA" \
    "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/$PAPER_BUILD" \
    | jq -r '.downloads."server:default".url')
  echo "Téléchargement de $URL"
  curl -fsSL -H "User-Agent: $UA" -o paper.jar "$URL"
fi

# ---- ProtocolLib (dépendance du plugin) : build de développement, le seul qui suit les dernières versions de Minecraft ----
PROTOCOLLIB_URL="${PROTOCOLLIB_URL:-https://github.com/dmulloy2/ProtocolLib/releases/download/dev-build/ProtocolLib.jar}"
echo "Téléchargement de ProtocolLib"
curl -fsSL -H "User-Agent: $UA" -o plugins/ProtocolLib.jar "$PROTOCOLLIB_URL"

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
# Ne jamais laisser le serveur tourner si le script s'interrompt.
trap 'kill "$PID" 2>/dev/null || true' EXIT

started=0
for ((i = 0; i < TIMEOUT; i++)); do
  if grep -q 'Done (' server.log; then started=1; break; fi
  if ! kill -0 "$PID" 2>/dev/null; then break; fi
  sleep 1
done

if [[ $started -eq 1 ]]; then
  sleep 3
  echo "stop" >&3
  # Arrêt propre, mais borné : au bout de 60 s on tue le serveur.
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

echo "----- server.log -----"
cat server.log
echo "----------------------"

fail=0
if [[ $started -ne 1 ]]; then echo "::error::Le serveur n'a pas fini de démarrer en ${TIMEOUT}s"; fail=1; fi
if ! grep -q '\[Intrus\] Enabling Intrus' server.log; then echo "::error::Le plugin Intrus ne s'est pas activé"; fail=1; fi
if [[ ! -f plugins/Intrus/config.yml ]]; then echo "::error::plugins/Intrus/config.yml n'a pas été créé au premier démarrage"; fail=1; fi
if ! grep -q "L'intrus est prêt\." server.log; then echo "::error::Message « L'intrus est prêt. » absent : onEnable n'est pas allé au bout"; fail=1; fi
if grep -Eq 'Error occurred while enabling Intrus|Could not load .*Intrus|\[Intrus\].*(Exception|ERROR|SEVERE)|Intrus.*(ERROR|SEVERE)' server.log; then
  echo "::error::Erreur du plugin Intrus au démarrage"; fail=1
fi
if grep -Eq 'Exception' server.log && grep -A5 'Exception' server.log | grep -q 'com\.intrus'; then
  echo "::error::Exception venant de com.intrus dans les logs"; fail=1
fi
exit $fail
