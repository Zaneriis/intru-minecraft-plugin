'use strict';
// Joue les scénarios de bots contre un serveur déjà démarré.
// Usage : node run.js            (tous les scénarios)
//         SCENARIO=partie node run.js   (ceux dont le nom de fichier contient « partie »)
const fs = require('fs');
const path = require('path');
const { Client, sleep } = require('./lib/client');
const { Context } = require('./lib/context');

const HOST = process.env.BOT_HOST || '127.0.0.1';
const PORT = Number(process.env.BOT_PORT || 25565);
const VERSION = process.env.BOT_MC_VERSION || '26.1'; // version du protocole du client (voir bots/README.md)

async function main() {
  const dir = path.join(__dirname, 'scenarios');
  const filter = process.env.SCENARIO;
  const files = fs
    .readdirSync(dir)
    .filter((f) => f.endsWith('.js') && (!filter || f.includes(filter)))
    .sort();
  if (files.length === 0) throw new Error('Aucun scénario à jouer.');

  console.log(`Connexion des bots à ${HOST}:${PORT} (client ${VERSION})…`);
  const opts = { host: HOST, port: PORT, version: VERSION };
  const admin = await Client.connect('Admin', opts);
  const players = {};
  for (const name of ['Alice', 'Bob', 'Carol']) {
    players[name] = await Client.connect(name, opts);
  }
  const ctx = new Context(admin, players);
  ctx.opts = opts; // pour connecter d'autres bots en cours de scénario
  ctx.serverDir = process.env.SERVER_DIR; // dossier du serveur : fichiers du plugin (config.yml, spectateurs.yml…)
  await sleep(2000);

  let failed = 0;
  for (const file of files) {
    const scenario = require(path.join(dir, file));
    const started = Date.now();
    process.stdout.write(`▶ ${scenario.name} (${file})\n`);
    try {
      await ctx.reset();
      let timer;
      try {
        await Promise.race([
          scenario.run(ctx),
          new Promise((_, reject) => {
            timer = setTimeout(() => {
              ctx.abort(); // le scénario continue en arrière-plan : on lui coupe ses commandes
              reject(new Error(`Scénario trop long (> ${(scenario.timeout || 120000) / 1000} s).`));
            }, scenario.timeout || 120000);
          }),
        ]);
      } finally {
        clearTimeout(timer); // sans cela, le délai d'un scénario réussi interrompt le suivant
      }
      console.log(`  ✓ réussi en ${((Date.now() - started) / 1000).toFixed(1)} s`);
    } catch (err) {
      failed++;
      console.log(`  ✗ ÉCHEC : ${err.message}`);
      for (const c of ctx.everyone) console.log(c.dump(0, 12));
      if (ctx.aborted) {
        console.log('  Délai dépassé : la suite est arrêtée pour ne pas enchaîner des échecs sans rapport.');
        break;
      }
    }
  }

  await ctx.reset().catch(() => {});
  for (const c of ctx.everyone) await c.quit();
  console.log(failed === 0 ? `\nTous les scénarios (${files.length}) sont passés.` : `\n${failed} scénario(s) en échec sur ${files.length}.`);
  process.exit(failed === 0 ? 0 : 1);
}

main().catch((err) => {
  console.error(`Erreur du lanceur : ${err.stack || err.message}`);
  process.exit(1);
});
