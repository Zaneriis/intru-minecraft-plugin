'use strict';
// PR 3 bis : statut spectateur gardé dans spectateurs.yml, pack de ressources exigé, joueur qui arrive en cours
// de partie (spectateur jusqu'à la fin, puis joueur), le spectateur ne voit jamais ce qui est réservé à l'intrus.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { Client, sleep } = require('../lib/client');
const { offlineUuid } = require('../lib/offline-uuid');

const rosterFile = () => path.join(process.env.SERVER_DIR, 'plugins', 'Intrus', 'spectateurs.yml');

module.exports = {
  name: 'Inscription : spectateurs gardés sur disque, pack exigé, arrivée en cours de partie',
  timeout: 150000,
  async run(ctx) {
    // Le statut de spectateur est écrit sur disque (et relu au redémarrage : RosterTest), puis retiré.
    await ctx.cmd('spectateur Bob');
    await sleep(300);
    assert.ok(fs.readFileSync(rosterFile(), 'utf8').includes(offlineUuid('Bob')), 'Bob doit être dans spectateurs.yml');
    await ctx.cmd('joueur Bob');
    await sleep(300);
    assert.ok(!fs.readFileSync(rosterFile(), 'utf8').includes(offlineUuid('Bob')), 'Bob ne doit plus être dans spectateurs.yml');

    // Pack exigé : le lancement est refusé et nomme les joueurs sans pack (les bots n'en acceptent aucun).
    await ctx.cmd('config resource-pack.required true');
    const refused = (await ctx.cmd('start', 800)).join(' | ');
    assert.match(refused, /Pack de ressources non accepté par/, refused);
    for (const name of ['Alice', 'Bob', 'Carol']) assert.ok(refused.includes(name), `${name} doit être nommé : ${refused}`);
    assert.match(await ctx.status(), /Aucune partie/);
    await ctx.cmd('config resource-pack.required false');

    // Un joueur qui arrive pendant la partie regarde en spectateur, sans rien voir du rôle de l'intrus.
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    const dave = await Client.connect('Dave', ctx.opts);
    try {
      await dave.waitUntil(() => dave.gameMode() === 'spectator', { label: 'Dave en spectateur' });
      await dave.waitFor('chat', (e) => e.text.includes('Une partie est en cours'), { label: 'message au joueur en retard' });
      await ctx.cmd('skip', 400); // le rôle est révélé à l'intrus
      await sleep(500);
      assert.equal(dave.texts('chat').filter((t) => t.includes("Tu es l'intrus !")).length, 0, 'le spectateur ne doit pas recevoir le rôle');
      assert.ok(!dave.find('title', (e) => e.text.includes("Tu es l'intrus")), 'ni le titre');
      assert.ok(!dave.find('sound', (e) => e.desc.includes('dulia:intrus.role')), 'ni le son');
      // Fin de partie : il retrouve son mode de jeu et sera joueur à la partie suivante.
      await ctx.cmd('stop', 500);
      await dave.waitUntil(() => dave.gameMode() === 'survival', { label: 'Dave de retour en survie' });
      const lines = (await ctx.cmd('liste')).join(' | ');
      assert.match(lines, /Joueurs \(5\)/, lines);
      assert.match(lines, /Spectateurs \(0\)/, lines);
    } finally {
      await dave.quit();
    }
    await sleep(500);
  },
};
